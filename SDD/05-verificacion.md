# Registro de verificación

## Fase 3: base del proyecto

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima.

### Implementación disponible

- pom.xml con parent Spring Boot 3.5.16 y compilación release 21, sin preview.
- ProductsApplication como punto de entrada y configuración WebFlux con H2/R2DBC en memoria.
- Dependencias de validación, JUnit 5, Mockito, reactor-test y WebTestClient administradas por el BOM.
- Maven Wrapper oficial 3.3.4 con Maven 3.9.9. Lanzadores propios Windows/POSIX sin comentarios explicativos, JAR sin modificar y avisos legales conservados.
- SHA-256 de la distribución fijado en maven-wrapper.properties. El ZIP se contrastó con el SHA-512 oficial de Apache antes de fijar ese hash.
- Wrapper JAR descargado por HTTPS desde Maven Central, comprobado con su SHA-1 publicado; SHA-256 local 4e2fbf6554bc8a4702cdfdd3bef464f423393d784ddbb037216320ce55d5e4e1.
- JaCoCo 0.8.14 con agente e informe, agente Mockito explícito combinado con argLine de JaCoCo.
- README inicial, exclusiones Git y reglas de fin de línea. Los logs documentales de SDD se conservan como evidencia.
- Diseño y ADR actualizados a Controller → Service → ReactiveCrudRepository por acuerdo del usuario.

### Resultados ejecutados

| Comprobación | Resultado | Evidencia |
|---|---|---|
| mvnw.cmd -B -ntp clean verify | BUILD SUCCESS; fuentes y tests compilados con release 21, ejecutados con JDK 24.0.2 | evidencias/fase3/maven-verify.log |
| ProductsApplicationTest | 2 pruebas, 0 fallos, 0 errores, 0 omitidas | evidencias/fase3/tests.txt |
| Servidor WebFlux real | Contexto reactivo y puerto dinámico de Netty; WebTestClient recibe 404 en ruta todavía no implementada | Pruebas de arranque y log Maven |
| H2/R2DBC | SELECT 1 mediante DatabaseClient y StepVerifier devuelve 1 | Prueba connectsToH2UsingR2dbc |
| JAR empaquetado | java -jar inicia Netty, recibe petición HTTP y se detiene el proceso de prueba | evidencias/fase3/jar-check.txt y jar-startup.log |
| Wrapper Windows sin Maven en PATH | Usa Maven 3.9.9 descargado en .m2/wrapper/dists, independiente del Maven de IntelliJ | evidencias/fase3/wrapper-version.txt |
| Lanzador POSIX | mvnw -version correcto mediante Git sh de Windows | evidencias/fase3/wrapper-posix-version.txt |
| Árbol de dependencias | Generado por dependency:tree y revisado para evitar Spring MVC, starter JDBC y JPA | evidencias/fase3/dependency-tree.txt |
| Informe inicial JaCoCo | target/site/jacoco/index.html generado; analiza la clase de arranque | Log Maven y archivo local de informe |

Los primeros intentos del listado de dependencias y de la shell POSIX requirieron ajustar el quoting de PowerShell y eliminar la dependencia externa de dirname. Las evidencias finales corresponden a comandos correctos con salida 0. No se ocultaron fallos de pruebas.

El árbol resuelto incluye Spring Data R2DBC 3.5.13, reactor-core 3.7.19, r2dbc-h2 1.0.1.RELEASE, H2 2.3.232, JUnit Jupiter 5.12.2 y Mockito 5.17.0. spring-jdbc aparece transitivamente a través de Spring Data; no se añadió starter-jdbc ni se configuró DataSource ni acceso a datos por JDBC. La conexión ejecutada por la prueba usa DatabaseClient de R2DBC.

### Límites y trabajo posterior

- No existen controladores, servicios ni repositorios de negocio. La estructura se creará conforme se implemente cada capa; no se agregan clases vacías.
- La URL H2 en memoria y spring.sql.init.mode=never son transitorias de esta fase. La fase 4 incorporará archivo persistente, esquema idempotente e inicialización obligatoria.
- La aserción de 404 para /api/v1/products comprueba el estado actual del arranque y se actualizará al implementar esa ruta en fase 5.
- No hay umbral de cobertura de servicios configurado todavía porque no existen servicios. La regla JaCoCo del 70 % se añadirá y verificará en fase 6; no se presenta un informe vacío como cumplimiento.
- Linux y Java 21 como runtime de contenedor se comprobarán en fase 7. La prueba POSIX actual usa Git sh sobre Windows, no un entorno Linux.
- JDK 24 muestra avisos de acceso nativo de Maven y Unsafe de Netty; no afectaron el build. No se agregan opciones para silenciarlos globalmente.
- Dockerfile, Compose de la solución, ejemplos cURL y README final están pendientes de fases 7 y 8.

### Referencias

- [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/): bootstrap mediante JAR y distribución descargada.
- [Checksum SHA-512 oficial de Maven 3.9.9](https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip.sha512).
- [JAR Wrapper 3.3.4](https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.3.4/maven-wrapper-3.3.4.jar).

## Fase 4: persistencia de productos

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima.
Esta fase sustituye la configuración temporal descrita en el apartado histórico de fase 3.

### Implementación disponible

- Product: clase inmutable con @Table, @Id, BigDecimal e identificador nullable antes de insertar. withId permite asignar el ID generado sin mutar el objeto original.
- ProductRepository extiende ReactiveCrudRepository. Listado ordenado por ID y UPDATE/DELETE explícitos con parámetros y filas afectadas; sin upsert para reemplazos.
- schema.sql: tabla products con identity, SKU único, NOT NULL, tamaños, DECIMAL(12,2) y CHECK para precio y stock.
- Configuración predeterminada r2dbc:h2:file:///./data/products y creación automática de data/products.mv.db. Esquema requerido en cada inicio, fail-fast y CREATE TABLE IF NOT EXISTS sin borrado de datos.
- Perfil test mantiene memoria aislada. La prueba de reinicio usa @TempDir, cierra los contextos y reabre el mismo archivo.

### Resultados ejecutados

Comando final: mvnw.cmd -o -B -ntp verify. BUILD SUCCESS.

| Grupo | Casos ejecutados | Resultado |
|---|---|---|
| ProductsApplicationTest | 2 | Arranque WebFlux y conexión R2DBC correctos. |
| ProductRepositoryTest | 21 | ID generado, mapeo, orden, límites, null, unicidad, concurrencia, reemplazo, borrado y restricciones correctos. |
| ProductFilePersistenceTest | 2 | Reinicio conserva registros y secuencia; esquema ausente impide arrancar. |
| Total | 25 | 0 fallos, 0 errores, 0 omitidos. |

El test de reinicio crea una base en una carpeta anidada cuyo nombre incluye espacios y #. Tras cerrar y reabrir el contexto, verifica el producto original, vuelve a insertar y comprueba que el nuevo ID es mayor. El mismo schema.sql se ejecuta en ambos arranques sin perder filas.

La prueba concurrente suscribe dos inserciones en Schedulers.parallel, materializa sus resultados y exige exactamente un éxito, un error de la restricción de SKU y una fila final. No usa sleeps ni una consulta previa de existencia como garantía.

La prueba de conflicto en reemplazo comprueba que ninguno de los campos originales se modifica. La prueba de borrado y reemplazo inexistente comprueba contadores 1, 0 y 0, y catálogo vacío final.

Se verificaron SQLState 23505 para SKU duplicado y su marcador de restricción, 23502 para NOT NULL, 23513 para CHECK y 22001 para tamaños/precisión. Las pruebas reflejan la clasificación real del driver; no asumen que todos esos errores usan la misma subclase Spring.

Se inició el JAR con la configuración predeterminada y puerto dinámico: encontró el repositorio, inicializó el esquema, creó data/products.mv.db y respondió HTTP. La ruta de productos sigue devolviendo 404 porque el controlador se implementará en fase 5. Se detuvo únicamente el proceso de prueba.

### Evidencias y límites

- evidencias/fase4/maven-verify.log
- evidencias/fase4/tests.txt
- evidencias/fase4/jar-check.txt
- evidencias/fase4/jar-startup.log
- evidencias/fase4/jar-stderr.log
- evidencias/fase4/revision-final.txt

El log contiene un arranque fallido esperado para missing-schema.sql: lo provoca y comprueba el test de fail-fast. El resumen final confirma que esa prueba pasa.

Durante desarrollo se corrigieron una composición Mono/Flux en una prueba y las expectativas de clasificación de errores del driver. El entorno restringido impedía abrir el loopback de Netty; la verificación final se ejecutó fuera de esa restricción. Las evidencias finales corresponden al código corregido y a la ejecución exitosa.

Pendientes: normalización y validaciones previas, servicios, contratos HTTP y traducción de errores en fase 5; cobertura de servicios en fase 6; volumen Docker en fase 7. DECIMAL(12,2) no sustituye la validación de escala antes de escribir.

## Fase 5: CRUD, validaciones y errores

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima.
Los pendientes de negocio descritos en los apartados históricos anteriores quedan implementados por esta fase.

### Implementación disponible

- ProductController: POST, GET de colección, GET por ID, PUT y DELETE en /api/v1/products.
- ProductService: casos de uso con Mono/Flux y acceso directo a ProductRepository, validaciones diferidas antes de I/O, ausencia explícita y reemplazo sin upsert.
- ProductDraft y ProductValidator: normalización, Bean Validation, precio sin redondeo, límites, campos obligatorios y mensajes en español.
- Records para entrada, salida, infracciones y errores. Mapeos explícitos sin filtrar el modelo persistente al contrato HTTP.
- Jackson estricto: campos desconocidos, ID en cuerpo, números como strings, texto como números, fracciones en stock y tipos incompatibles rechazados.
- SKU duplicado identificado mediante SQLState 23505 y marcador uq_products_sku; solo ese caso se convierte en 409.
- ApiErrorFactory con reloj UTC, advice y fallback WebExceptionHandler; formato uniforme para 400, 404, 405, 409, 415 y 500. Allow se conserva para 405. Mensajes de fallos internos sanitizados.
- Listado Flux en el servicio, reunido como arreglo en el límite HTTP. Ausencia de llamadas bloqueantes explícitas o suscripciones manuales en fuentes de aplicación.

### Verificación ejecutada

Comando: mvnw.cmd -o -B -ntp verify. BUILD SUCCESS.

| Grupo | Casos | Resultado |
|---|---|---|
| ProductApiTest | 50 | CRUD completo, normalización, estados, validaciones, límites, JSON estricto, errores anteriores al controlador y concurrencia correctos. |
| ProductApiFailureTest | 2 | Fallos simulados del repositorio producen 500 sanitizado y no un falso éxito o conflicto. |
| ProductsApplicationTest | 2 | Arranque HTTP con ruta de productos activa y conexión R2DBC correctos. |
| ProductRepositoryTest | 21 | Pruebas de almacenamiento conservadas y correctas. |
| ProductFilePersistenceTest | 2 | Reinicio y esquema obligatorio conservados y correctos. |
| Total | 77 | 0 fallos, 0 errores, 0 omitidos. |

Los 50 casos de API incluyen conjuntos parametrizados. Cada cuerpo inválido se verifica tanto en POST como en PUT; los casos de campo usan VALIDATION_ERROR y los problemas de decodificación usan INVALID_REQUEST. Se comprueba que no queden filas tras esos rechazos.

Se verifican 0.01, 9999999999.99, stock 0 y stock int32 máximo como valores válidos; precio cero, negativo, 1.001, 1.000 y exceso de rango como inválidos. También se comprueban límites después de recortar espacios, descripción ausente/null/en blanco e ID positivo fuera de rango.

Los casos de conflicto y validación fallida de PUT recuperan el producto original para verificar que todos los campos permanezcan intactos. PUT sobre ID inexistente con cuerpo válido devuelve 404 aunque su SKU pertenezca a otro producto; con cuerpo inválido devuelve primero 400.

La prueba concurrente usa WebClient contra el puerto real de Netty. Envía dos solicitudes con SKU equivalentes tras normalización y comprueba exactamente 201 y 409, código SKU_ALREADY_EXISTS y una fila final.

Los fallos simulados con Mockito sobre ProductRepository comprueban 500 para lectura e integridad no reconocida. La respuesta no incluye el SQL ni detalles privados de la excepción. El log del servidor sí conserva la causa para diagnóstico.

Se ejecutó el JAR por separado sobre H2 en un archivo temporal aislado: POST 201, GET colección e ID 200, PUT 200, DELETE 204 y GET posterior 404. Se comprobaron Location, normalización y limpieza de descripción omitida. No se modificó data/products.mv.db y se detuvo el proceso de prueba.

### Evidencias

- evidencias/fase5/maven-verify.log
- evidencias/fase5/tests.txt
- evidencias/fase5/jar-crud.txt
- evidencias/fase5/jar-startup.log
- evidencias/fase5/jar-stderr.log
- evidencias/fase5/revision-final.txt

El log incluye fallos intencionalmente simulados y el arranque fallido del test de esquema ausente; el resumen final confirma que todos esos casos pasaron. Durante desarrollo se corrigió un error de tipos genéricos en una aserción de prueba antes de la ejecución final correcta.

### Pendientes

La fase 6 agregará pruebas unitarias específicas de servicios y controladores, completará escenarios de error y configurará/comprobará el umbral JaCoCo del 70 % de líneas de servicios. El informe actual se genera, pero el build todavía no rechaza cobertura insuficiente.

Docker, persistencia mediante volumen y pruebas del despliegue corresponden a fase 7. README final y ejemplos de consumo verificables corresponden a fase 8.

Referencia técnica consultada: [manejo de excepciones de WebFlux 6.2](https://docs.spring.io/spring-framework/reference/6.2/web/webflux/controller/ann-exceptions.html). La validación se aplica explícitamente sobre ProductDraft en el servicio, después de normalizar, sin depender exclusivamente de anotaciones en el controlador.

## Fase 6: pruebas unitarias y cobertura obligatoria

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima.
Se completan los pendientes de pruebas y umbral descritos en las fases anteriores. No se modificó el código de aplicación ni el contrato HTTP para esta fase.

### Pruebas incorporadas

| Grupo nuevo | Casos | Alcance |
|---|---|---|
| ProductServiceTest | 23 | Servicio sin contexto Spring, ProductRepository simulado con Mockito, validación real y resultados verificados con StepVerifier y tiempos máximos. |
| ProductValidatorTest | 4 | Normalización independiente de idioma, campos obligatorios null, escala decimal y límite UTF-16. |
| ProductControllerTest | 20 | Slice WebFluxTest con ProductService simulado, WebTestClient y Clock fijo UTC. Sin H2 o repositorio en el slice. |
| Grupos anteriores | 77 | Integración HTTP/H2, fallos simulados, arranque, repositorio y reinicio. |
| Total | 124 | 0 fallos, 0 errores, 0 omitidos. |

Los tests de servicio comprueban que no hay acceso al repositorio antes de suscribirse ni ante entradas inválidas; éxito, ausencia y propagación de errores; diferenciación precisa del SKU duplicado; UPDATE sin INSERT o segunda lectura; producto desaparecido entre SELECT y UPDATE; DELETE sin falso éxito ante fallo. No usan mocks para sustituir la lógica que se mide.

Los tests de controlador verifican DTOs, Location, estados, delegación, JSON estricto, IDs inválidos sin invocar el servicio, Allow y Content-Type. Un Flux que emite un producto y luego falla produce 500 con el formato de error, no una respuesta parcial 200. El Clock fijo permite verificar el timestamp exacto y la ausencia de query string en path.

La prueba de idioma cambia temporalmente el locale a turco y lo restaura en finally; tiene ResourceLock para esa configuración compartida. El servicio sigue usando Locale.ROOT.

### Regla de construcción

Comando normal ejecutado: mvnw.cmd -B -ntp clean verify. Resultado: BUILD SUCCESS.

Orden de verificación:

1. Maven Enforcer 3.5.0 con RequireFilesExist: datos JaCoCo y clases ProductService/ProductValidator requeridos.
2. Informe general JaCoCo, incluyendo todas las capas.
3. jacoco:check, ejecución service-coverage: analizar com/challenge/products/service/** sin excludes, BUNDLE/LINE/COVEREDRATIO mínimo 0.70 y haltOnFailure=true.
4. Límite adicional BUNDLE/LINE/TOTALCOUNT mínimo 1, para no aceptar análisis vacío.

La propiedad coverage.dataFile, con valor normal target/jacoco.exec, es compartida por el agente, el informe, la comprobación de existencia y el check. Las pruebas negativas usan valores alternativos y nuevos; el porcentaje requerido permanece fijo.

### Cobertura medida

| Alcance | Líneas cubiertas | Líneas sin cubrir | Porcentaje | Mínimo |
|---|---|---|---|---|
| ProductService y ProductValidator agregados | 48 | 0 | 100 % | 70 % |

El cálculo se extrajo de los contadores LINE del paquete service en jacoco.xml. No corresponde al porcentaje global del proyecto ni afirma 100 % de ramas. Las dos clases de servicios están incluidas, sin exclusiones. El informe HTML está en target/site/jacoco/index.html; se conservan XML, CSV y resumen JSON de esa ejecución en evidencias/fase6.

### Pruebas de rechazo de la regla

| Comprobación | Procedimiento ejecutado | Resultado esperado y observado |
|---|---|---|
| Cobertura insuficiente | Ejecutar test solo de ProductControllerTest, con ProductService simulado y coverage.dataFile apuntando a un archivo nuevo; invocar jacoco:check@service-coverage con la configuración real. | Cobertura de servicios 0 %. Maven termina con salida 1: mínimo esperado 0.70. |
| Datos ausentes | Invocar enforcer:enforce@coverage-inputs con coverage.dataFile apuntando a un nombre nuevo inexistente. | RequireFilesExist rechaza el archivo ausente. Maven termina con salida 1. |

No se elevó artificialmente el umbral ni se cambió el código productivo para provocar esos rechazos. No se borraron archivos ni clases. Un SHA-256 antes/después comprobó que target/jacoco.exec de la ejecución correcta permaneció intacto. El informe HTML/XML normal no se regeneró con los datos negativos.

Los BUILD FAILURE de coverage-negative.log y coverage-missing.log son resultados intencionales de esas pruebas. El build normal está registrado por separado con sus 124 casos y BUILD SUCCESS.

### Evidencias

- evidencias/fase6/maven-verify.log
- evidencias/fase6/tests.txt
- evidencias/fase6/jacoco.xml
- evidencias/fase6/jacoco.csv
- evidencias/fase6/coverage-summary.json
- evidencias/fase6/coverage-negative.log y coverage-negative-result.txt
- evidencias/fase6/coverage-missing.log y coverage-missing-result.txt
- evidencias/fase6/revision-final.txt

Referencias: [jacoco:check](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html), [RequireFilesExist](https://maven.apache.org/enforcer/enforcer-rules/requireFilesExist.html) y [WebFluxTest de Boot 3.5](https://docs.spring.io/spring-boot/3.5/api/java/org/springframework/boot/test/autoconfigure/web/reactive/WebFluxTest.html).

Pendientes: fase 7 para imagen, Compose y persistencia mediante volumen; fase 8 para README final, ejemplos verificables y revisión de entrega.

## Fase 7: Docker, Compose y persistencia por volumen

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima. Los logs del contenedor usan UTC; los eventos posteriores a las 19:00 locales aparecen fechados el 27 en esos logs.

### Archivos implementados

- Dockerfile: etapas build y runtime, ambas basadas en Temurin 21.0.13.1_2 Ubuntu Jammy y fijadas por digest. Build con Wrapper y clean verify, runtime con JRE y JAR solamente.
- docker-compose.yml: servicio products, imagen products-service:local, puerto 127.0.0.1:8080 predeterminado, volumen products-data en /app/data, parada con gracia de 30 segundos y reinicio unless-stopped.
- .dockerignore: contexto limitado a fuentes, pom, lanzador POSIX y Wrapper. Excluye datos locales, target, SDD y archivos de entorno.
- scripts/verify-docker.ps1: verificación reproducible desde PowerShell 7 de CRUD, errores y recreación con el mismo volumen. Su ejecución correcta elimina exclusivamente su producto temporal y conserva los datos previos.
- README: comando único de construcción/arranque, estado, logs, parada conservando datos y uso de APP_PORT.

### Construcción y ejecución

Comando ejecutado desde la raíz:

```sh
docker compose --progress plain up --build --detach --wait --wait-timeout 120
```

Resultado: imagen construida, volumen nuevo creado y servicio healthy. No se utilizó el JAR del host; target está fuera del contexto de construcción. El build usa Maven 3.9.9 descargado por el Wrapper y Java 21 dentro de Linux.

| Verificación Linux/amd64 | Resultado |
|---|---|
| Java de build y runtime | Temurin 21.0.13.1+2-LTS |
| Pruebas ejecutadas en el build | 124, sin fallos, errores ni omitidas |
| Cobertura de líneas de servicios | 48 cubiertas, 0 sin cubrir, 100 % |
| Umbral obligatorio | 70 %, check correcto |
| Usuario y grupo del runtime | 10001:10001, app |
| Contenido del runtime | JRE y JAR; sin javac, mvn, /workspace o /app/src |
| Comprobación de disponibilidad | Healthcheck HTTP del catálogo, estado healthy |
| Datos | products-service_products-data en /app/data |

Se extrajeron jacoco-linux.xml y los ocho reportes de Surefire desde la etapa build usando la caché ya generada. Esa extracción no volvió a ejecutar los tests; el contenedor de extracción y su etiqueta temporal se retiraron al terminar. Se mantienen los reportes originales de Windows de fase 6 separados de los reportes Linux.

### Comprobación de persistencia y API

Se ejecutó scripts/verify-docker.ps1 con el servicio iniciado:

1. Confirmar Java 21, UID 10001, healthcheck y volumen.
2. Leer catálogo inicial vacío y crear producto temporal con SKU y textos para normalizar; respuesta 201 y Location utilizable.
3. Comprobar listado y existencia del archivo H2 dentro del volumen.
4. Detener el servicio normalmente, conservando el volumen. El log registra Graceful shutdown complete.
5. Recrear con docker compose up --force-recreate --detach --wait. El ID del contenedor cambia y el nombre del volumen permanece igual.
6. Recuperar por ID el producto persistido y comparar SKU, nombre, descripción, precio y stock.
7. Verificar SKU duplicado 409 y precio inválido 400.
8. Reemplazar con PUT, conservar ID, modificar campos y limpiar descripción omitida.
9. Eliminar el producto con 204 sin cuerpo; GET posterior 404. Catálogo final vacío, igual que al inicio.

Resultado: PASS. No se borró el volumen, no se modificó la base local data/products.mv.db y el servicio queda iniciado en http://localhost:8080/api/v1/products con el catálogo vacío. El volumen conserva su esquema y secuencia de identificadores, por lo que el siguiente ID no tiene obligación de ser 1.

### Imágenes base fijadas

| Etapa | Referencia |
|---|---|
| build | eclipse-temurin:21.0.13.1_2-jdk-jammy@sha256:b2711c65970c1227197c29c46e669bfdbb137524e9da0e664703a140ec25a040 |
| runtime | eclipse-temurin:21.0.13.1_2-jre-jammy@sha256:a8bff88f760e87e0c8844f8461f807c203fd5e8f78c951c843024647e965eaf5 |

Los digests se obtuvieron del motor Docker tras descargar las imágenes oficiales. La versión Java se comprobó ejecutándola. Fijar las bases no supone prometer un build byte a byte idéntico ni validar arquitecturas distintas de amd64.

### Evidencias

- evidencias/fase7/compose-up-build.log: construcción, 124 tests, check de cobertura y estado healthy.
- evidencias/fase7/compose-config.json: configuración Compose resuelta.
- evidencias/fase7/compose-verification.json: resultado de la prueba, IDs de contenedores distintos y volumen conservado.
- evidencias/fase7/container-before-recreate.log y container-final.log: arranque, cierre normal y nuevo arranque.
- evidencias/fase7/compose-stop.log y compose-recreate.log: acciones de ciclo de vida.
- evidencias/fase7/image-runtime.json y compose-ps.json: imagen, usuario, puerto, montaje y estado.
- evidencias/fase7/base-images.txt, docker-version.txt y compose-version.txt.
- evidencias/fase7/linux-tests.txt y linux-tests/: reportes de las ocho clases de pruebas.
- evidencias/fase7/jacoco-linux.xml y linux-summary.json: cobertura y resumen del build Java 21/Linux.
- evidencias/fase7/build-reports.log: recuperación de la etapa build desde caché.
- evidencias/fase7/revision-final.txt: revisión documental y estructural de cierre.

Referencias consultadas: [construcción multietapa de Docker](https://docs.docker.com/build/building/multi-stage/), [servicios Compose](https://docs.docker.com/reference/compose-file/services/) e [imágenes oficiales Temurin](https://hub.docker.com/_/eclipse-temurin).

Pendiente únicamente fase 8: README final con ejemplos cURL completos, limpieza y revisión integral de requisitos y entrega. No se publicó la imagen en un registro remoto.

## Fase 8: documentación, ejemplos y entrega

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima.
Los pendientes descritos en los apartados históricos quedan resueltos. El resultado vigente se resume en 07-entrega.md.

### Documentación y revisión

- README completado con ejecución Docker en un comando, requisitos del host, compilación y ejecución local, tests, generación/ubicación de cobertura y cinco operaciones cURL.
- Ejemplos de entrada en JSON UTF-8: create-product, replace-product e invalid-product. Se documenta cómo usar el ID recibido, sin asumir 1, y la diferencia entre alias de PowerShell y curl.exe.
- Relectura de ambas páginas del PDF y contraste de los 16 requisitos trazados en la matriz con las fuentes y evidencias existentes.
- Revisión de responsabilidades: controlador HTTP y mapeos, servicio/validación, interfaz Spring Data y SQL parametrizado, errores uniformes y configuración separada. Inyección por constructor y modelo persistente inmutable.
- Código de aplicación sin JDBC explícito, bloqueos manuales, subscribe manual, TODO/FIXME pendientes o comentarios/Javadoc propios. Se conserva el límite del motor H2 documentado.
- No se modificó el código de aplicación en fase 8. Las 124 pruebas correctas y 48/48 líneas de servicios de las fases 6/7 corresponden al código entregado; no se repitieron suites solo por cambios documentales.

### Ejemplos cURL ejecutados

Cliente: curl.exe 8.22.0 de Windows. Instancia Compose temporal con proyecto, puerto y volumen nuevos, usando la imagen ya verificada de fase 7. Los archivos examples se enviaron sin alterar su contenido mediante --data-binary; las opciones de captura de cabeceras/cuerpo se añadieron únicamente para registrar resultados.

| Operación del ejemplo | Estado observado |
|---|---|
| GET inicial sin productos | 200 y [] |
| POST con create-product.json | 201, Location e ID generado |
| GET de colección | 200 con el producto |
| GET del ID recibido | 200 |
| POST repetido | 409 SKU_ALREADY_EXISTS |
| POST con invalid-product.json | 400 VALIDATION_ERROR, campos price y stock |
| PUT con replace-product.json | 200, mismo ID, SKU actualizado y description:null |
| DELETE | 204, cuerpo vacío |
| GET del ID eliminado | 404 PRODUCT_NOT_FOUND |
| GET final de colección | 200 y [] |

Se comprobaron los textos con acentos y valores numéricos. Resultado PASS. El proyecto/volumen temporales se retiraron, previa comprobación de su etiqueta de propiedad. No se detuvo ni recreó el servicio original de localhost:8080.

### Preparación de repositorio y paquete

Git local inicializado en main usando la identidad ya configurada en el equipo, sin cambios globales de identidad ni publicación remota. Código, SDD/PDF, Wrapper con archivos legales, Docker y ejemplos se incorporan al commit de entrega.

Se comprueban las exclusiones de target, data, archivos de entorno e IDE. El archivo mvnw se guarda con permiso de ejecución en Git. La revisión de diferencias staged se aplica a las fuentes y documentación; los logs originales en SDD se conservan como evidencia histórica.

El paquete ZIP se genera mediante git archive desde el commit, con raíz backend-reactive-challenge. Se verifica su integridad, presencia de archivos obligatorios y ausencia de .git, datos H2, compilados y archivos de entorno. Se entrega un checksum SHA-256 lateral y se comprueba el árbol de trabajo limpio al finalizar.

### Evidencias

- evidencias/fase8/curl-summary.json y respuestas/cabeceras numeradas 01 a 10.
- evidencias/fase8/examples-compose-up.log y examples-compose-down.log.
- evidencias/fase8/revision-final.txt: auditoría de documentos, contrato, fuentes, ejemplos y requisitos de entrega.
- Repositorio Git local: estado limpio comprobado después del commit y archivo ZIP derivado de ese commit.

La publicación del repositorio o de la imagen en un servicio remoto no se realizó. No queda trabajo requerido pendiente dentro del alcance desarrollado.
