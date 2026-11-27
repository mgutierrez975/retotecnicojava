param([string]$EvidenceDirectory = 'target/deployment-verification')

$ErrorActionPreference = 'Stop'
$projectDirectory = Split-Path -Parent $PSScriptRoot
Push-Location $projectDirectory

function Invoke-CheckedCompose {
    param([string[]]$ComposeArguments)
    & docker compose @ComposeArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Falló docker compose $($ComposeArguments -join ' ')"
    }
}

try {
    New-Item -ItemType Directory -Path $evidenceDirectory -Force | Out-Null
    $mapping = (& docker compose port products 8080).Trim()
    if ($LASTEXITCODE -ne 0 -or $mapping -notmatch ':(\d+)$') {
        throw 'No se encontró el puerto publicado de products'
    }
    $baseUrl = "http://127.0.0.1:$($Matches[1])/api/v1/products"
    $beforeId = (& docker compose ps --quiet products).Trim()
    if ($LASTEXITCODE -ne 0 -or -not $beforeId) {
        throw 'El servicio debe estar iniciado antes de verificarlo'
    }
    $before = (& docker inspect $beforeId | ConvertFrom-Json)[0]
    $volumeBefore = @($before.Mounts | Where-Object { $_.Destination -eq '/app/data' })[0].Name
    if (-not $volumeBefore -or $before.State.Health.Status -ne 'healthy') {
        throw 'El servicio no tiene volumen o no está healthy'
    }
    $runtime = (& docker compose exec -T products java -version 2>&1 | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or $runtime -notmatch '21\.0\.') {
        throw 'El runtime no es Java 21'
    }
    $user = (& docker compose exec -T products id | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or $user -notmatch 'uid=10001') {
        throw 'El servicio no usa el usuario previsto'
    }

    $baseline = @((Invoke-WebRequest -Uri $baseUrl).Content | ConvertFrom-Json)
    $sku = 'CHECK-' + [Guid]::NewGuid().ToString('N').Substring(0, 12).ToUpperInvariant()
    $body = @{
        sku = " $($sku.ToLowerInvariant()) "
        name = ' Persistencia Docker '
        description = ' Verificación temporal '
        price = 19.99
        stock = 3
    } | ConvertTo-Json -Compress
    $created = Invoke-WebRequest -Uri $baseUrl -Method Post -ContentType 'application/json; charset=utf-8' -Body $body
    $product = $created.Content | ConvertFrom-Json
    if ($created.StatusCode -ne 201 -or $product.sku -ne $sku -or $product.name -ne 'Persistencia Docker') {
        throw 'POST no creó y normalizó el producto'
    }
    if ($created.Headers.Location -ne "/api/v1/products/$($product.id)") {
        throw 'Location no corresponde al producto creado'
    }
    $itemUrl = "$baseUrl/$($product.id)"
    $listed = @((Invoke-WebRequest -Uri $baseUrl).Content | ConvertFrom-Json)
    if ($listed.Count -ne $baseline.Count + 1) {
        throw 'GET de colección no incluye el producto'
    }
    Invoke-CheckedCompose -ComposeArguments @('exec', '-T', 'products', 'test', '-f', '/app/data/products.mv.db')

    Invoke-CheckedCompose -ComposeArguments @('stop', '--timeout', '30', 'products') *> "$evidenceDirectory/compose-stop.log"
    Invoke-CheckedCompose -ComposeArguments @('logs', '--no-color', 'products') *> "$evidenceDirectory/container-before-recreate.log"
    Invoke-CheckedCompose -ComposeArguments @('up', '--force-recreate', '--detach', '--wait', '--wait-timeout', '90') *> "$evidenceDirectory/compose-recreate.log"

    $afterId = (& docker compose ps --quiet products).Trim()
    $after = (& docker inspect $afterId | ConvertFrom-Json)[0]
    $volumeAfter = @($after.Mounts | Where-Object { $_.Destination -eq '/app/data' })[0].Name
    if ($afterId -eq $beforeId -or $volumeAfter -ne $volumeBefore -or $after.State.Health.Status -ne 'healthy') {
        throw 'La recreación no cambió el contenedor conservando el volumen'
    }
    $persisted = Invoke-RestMethod -Uri $itemUrl
    if ($persisted.id -ne $product.id -or $persisted.sku -ne $sku -or $persisted.name -ne 'Persistencia Docker' `
            -or $persisted.description -ne 'Verificación temporal' -or [decimal]$persisted.price -ne 19.99 `
            -or $persisted.stock -ne 3) {
        throw 'Los datos cambiaron tras recrear el contenedor'
    }

    $conflict = Invoke-WebRequest -Uri $baseUrl -Method Post -ContentType 'application/json' -Body $body -SkipHttpErrorCheck
    if ($conflict.StatusCode -ne 409 -or ($conflict.Content | ConvertFrom-Json).code -ne 'SKU_ALREADY_EXISTS') {
        throw 'El SKU duplicado no devolvió 409'
    }
    $invalid = Invoke-WebRequest -Uri $baseUrl -Method Post -ContentType 'application/json' `
        -Body '{"sku":"INVALID-001","name":"Prueba","price":0,"stock":0}' -SkipHttpErrorCheck
    if ($invalid.StatusCode -ne 400 -or ($invalid.Content | ConvertFrom-Json).code -ne 'VALIDATION_ERROR') {
        throw 'La entrada inválida no devolvió 400'
    }
    $replacementBody = @{ sku = $sku; name = 'Actualizado'; price = 0.01; stock = 0 } | ConvertTo-Json -Compress
    $updated = Invoke-WebRequest -Uri $itemUrl -Method Put -ContentType 'application/json' -Body $replacementBody
    $replacement = $updated.Content | ConvertFrom-Json
    if ($updated.StatusCode -ne 200 -or $replacement.id -ne $product.id -or $replacement.name -ne 'Actualizado' `
            -or $null -ne $replacement.description -or [decimal]$replacement.price -ne 0.01 -or $replacement.stock -ne 0) {
        throw 'PUT no reemplazó correctamente el producto'
    }
    $deactivated = Invoke-WebRequest -Uri $itemUrl -Method Delete
    $missing = Invoke-WebRequest -Uri $itemUrl -SkipHttpErrorCheck
    $final = @((Invoke-WebRequest -Uri $baseUrl).Content | ConvertFrom-Json)
    if ($deactivated.StatusCode -ne 204 -or $deactivated.RawContentLength -ne 0 `
            -or $missing.StatusCode -ne 404 -or $final.Count -ne $baseline.Count) {
        throw 'DELETE no desactivó únicamente el producto de prueba'
    }

    $reactivationBody = @{ sku = $sku; name = 'Actualizado'; price = 0.01; stock = 0; estado = $true } | ConvertTo-Json -Compress
    $reactivated = Invoke-WebRequest -Uri $itemUrl -Method Put -ContentType 'application/json' -Body $reactivationBody
    $activeProduct = $reactivated.Content | ConvertFrom-Json
    $visible = @((Invoke-WebRequest -Uri $baseUrl).Content | ConvertFrom-Json)
    if ($reactivated.StatusCode -ne 200 -or $activeProduct.id -ne $product.id -or $activeProduct.estado -ne $true `
            -or $visible.Count -ne $baseline.Count + 1) {
        throw 'PUT no reactivó el mismo producto'
    }
    $deactivatedAgain = Invoke-WebRequest -Uri $itemUrl -Method Delete
    $missingAgain = Invoke-WebRequest -Uri $itemUrl -SkipHttpErrorCheck
    $final = @((Invoke-WebRequest -Uri $baseUrl).Content | ConvertFrom-Json)
    if ($deactivatedAgain.StatusCode -ne 204 -or $missingAgain.StatusCode -ne 404 -or $final.Count -ne $baseline.Count) {
        throw 'La comprobación no dejó inactivo el producto de prueba'
    }

    $summary = [ordered]@{
        result = 'PASS'
        timestampUtc = [DateTime]::UtcNow.ToString('o')
        baseUrl = $baseUrl
        runtime = $runtime
        user = $user
        containerBefore = $beforeId
        containerAfter = $afterId
        volumeBefore = $volumeBefore
        volumeAfter = $volumeAfter
        persistedProductId = $product.id
        fixtureDeactivated = $true
        initialProductCount = $baseline.Count
        finalProductCount = $final.Count
        statuses = @{ create = 201; list = 200; readAfterRecreate = 200; replace = 200; deactivate = 204; reactivate = 200; deactivateAgain = 204; missing = 404; duplicate = 409; invalid = 400 }
    }
    $summary | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath "$evidenceDirectory/compose-verification.json" -Encoding utf8
    Invoke-CheckedCompose -ComposeArguments @('logs', '--no-color', 'products') *> "$evidenceDirectory/container-final.log"
    $summary | ConvertTo-Json -Depth 5
} finally {
    Pop-Location
}
