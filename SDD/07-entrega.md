# Entrega del reto

Estado: fases 0 a 8 completadas.
Fecha: 26 de noviembre de 2026, America/Lima.

## Resultado

Microservicio de productos con cinco operaciones HTTP, WebFlux y R2DBC, H2 persistente, validaciones y errores uniformes. Arquitectura acordada Controller → Service → ReactiveCrudRepository. Código propio sin comentarios ni Javadoc.

## Contenido de la entrega

| Elemento | Ubicación |
|---|---|
| Código de aplicación | src/main/java |
| Esquema y configuración | src/main/resources |
| Pruebas | src/test |
| Maven y Wrapper | pom.xml, mvnw, mvnw.cmd, .mvn/wrapper |
| Ejecución Docker | Dockerfile, docker-compose.yml, .dockerignore |
| Ejemplos de entrada | examples/create-product.json, replace-product.json, invalid-product.json |
| Instrucciones y cURL | README.md |
| Verificación del despliegue | scripts/verify-docker.ps1 |
| PDF, especificación, decisiones y evidencias | SDD |

target, data, archivos de entorno y configuración de IDE quedan excluidos del repositorio y del paquete ZIP. El JAR del Wrapper es un componente requerido del bootstrap y se incluye con sus archivos legales. Los logs conservados en SDD son evidencias intencionales, no logs de ejecución personal sin clasificar.

## Comandos principales

Construir y ejecutar con Docker desde la raíz:

```sh
docker compose up --build --detach --wait
```

Compilar y verificar localmente en Windows:

```powershell
.\mvnw.cmd clean verify
```

En Bash:

```sh
sh ./mvnw clean verify
```

Informe de cobertura generado: target/site/jacoco/index.html. El README incluye los cuerpos y comandos cURL de las cinco operaciones y los casos 400, 409 y 404. Usar el ID recibido en POST, sin asumir un valor fijo.

## Evidencia de aceptación

- 124 pruebas correctas, verificadas tanto en el entorno local como en el build Linux/Java 21.
- 100 % de líneas en servicios: 48 cubiertas de 48; mínimo obligatorio 70 %.
- Rechazo real de cobertura insuficiente y de datos JaCoCo ausentes comprobados en fase 6.
- Imagen construida desde fuentes con pruebas activas y bases fijadas por digest; contenedor final no root y healthy.
- Producto conservado al detener y recrear el contenedor usando el mismo volumen.
- Ejemplos JSON/cURL verificados con los archivos entregados en una instancia Compose temporal: POST 201, GET 200, PUT 200, DELETE 204, duplicado 409, validación 400 y consulta posterior 404.
- La instancia temporal y su volumen fueron retirados; el servicio original en localhost:8080 se conserva.
- Responsabilidades, inyección por constructor, SQL parametrizado y acceso a datos revisados. Sin TODO/FIXME de implementación, llamadas bloqueantes explícitas, suscripciones manuales o JDBC en el código de aplicación.

## Fuente y alcance

La matriz 06-matriz-cumplimiento.md identifica los 16 requisitos extraídos del PDF y separa los requisitos adicionales del usuario y las decisiones del proyecto. Los registros de fases anteriores se conservan como historial; sus pendientes se resolvieron en las fases indicadas.

Se conserva el límite interno de I/O del driver H2 descrito en el diseño y en README. El catálogo es acotado, de una instancia, sin autenticación, paginación o lógica de ventas, conforme al alcance especificado.

## Repositorio y paquete

Repositorio Git local en la raíz del proyecto, rama main. La entrega incluye un commit de base con el código, la documentación y las evidencias. El estado final del árbol de trabajo se comprueba después del commit.

Se genera un ZIP desde el árbol versionado, con carpeta raíz backend-reactive-challenge. El ZIP no incluye .git, datos H2 o productos de compilación. Su SHA-256 se entrega como archivo lateral junto al ZIP, fuera del repositorio para evitar autorreferencias del paquete.

No se requiere publicación remota para ejecutar o revisar esta entrega. No quedan fases de implementación pendientes dentro del alcance del reto.
