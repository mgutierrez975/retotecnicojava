# Registro de decisiones técnicas

Fecha: 26 de noviembre de 2026, America/Lima.
Estado: decisiones adoptadas para implementar; no equivalen a implementación verificada. Referencia detallada: 02-diseno.md.

| ID | Decisión y motivo | Consecuencia y verificación prevista |
|---|---|---|
| ADR-01 | Actualizada por acuerdo con el usuario antes de fase 3: Controller → Service → ReactiveCrudRepository, sin puerto ni adaptador adicional. | Servicio comprobable con Mockito sobre ProductRepository. Sustituye la propuesta inicial de ProductStore y R2dbcProductStore para reducir complejidad. |
| ADR-02 | Actualizada: modelo Product con anotaciones Spring Data; Records para borrador y contratos HTTP. | Un solo modelo persistente y DTOs separados. Sin ProductEntity ni mapper de persistencia duplicado; normalización explícita y sin Lombok. |
| ADR-03 | Java release 21, build local con JDK 24, Docker con Java 21. | Sin APIs posteriores a 21 ni preview. Comprobar build en fase 3 y runtime en fase 7. |
| ADR-04 | Boot 3.5.16 y BOM administrado; Maven Wrapper 3.9.9, JaCoCo 0.8.14. | Respetar Boot 3.x y resolver conjunto consistente. Prueba 3.5.7 de fase 0 no valida esta versión; comprobar en fase 3. |
| ADR-05 | H2 en archivo, acceso exclusivo mediante R2DBC y un volumen en Compose. | Conservación de datos, una instancia del servicio. Límite interno de bloqueo del driver documentado; no prometer garantía absoluta. |
| ADR-06 | schema.sql idempotente con inicialización always y fail-fast. | Arranque reproducible sin borrar registros; cambios de esquema futuros requieren una decisión nueva. |
| ADR-07 | SKU único por restricción de base, sin precheck como garantía. | Resolver carrera entre creaciones; clasificar solo la restricción esperada como 409. Validar con driver real. |
| ADR-08 | UPDATE y DELETE explícitos con filas afectadas; no upsert para PUT. | No recrear productos borrados entre lectura y escritura. Escrituras de una sentencia, sin transacción adicional. |
| ADR-09 | ProductDraft normaliza; ProductValidator valida en el servicio antes de I/O. | Pruebas directas del servicio conservan reglas aunque no pasen por HTTP. JSON inválido sigue siendo responsabilidad web. |
| ADR-10 | JSON estricto y parsing explícito de ID. | Coerciones y campos desconocidos no ocultan errores; ID inválido usa código de validación propio. |
| ADR-11 | Fábrica de errores común a advice y WebExceptionHandler. | El formato también cubre 405 y 415 previos al controlador. Probar contexto completo. |
| ADR-12 | Flux para negocio/listado y collectList en el límite HTTP. | Arreglo JSON estable y error antes de respuesta; consumo de memoria proporcional al catálogo completo, admitido por el alcance. |
| ADR-13 | JaCoCo sobre todas las clases service, mínimo agregado 70 % de líneas. | Umbral específico de servicios, sin excluir lógica. El informe general no sustituye la regla. |
| ADR-14 | Sin comentarios ni Javadoc en código, pruebas, SQL y archivos de configuración propios. | Las explicaciones e instrucciones se mantienen en SDD y README. Revisar esta convención durante implementación y entrega. |

## Aclaraciones derivadas del diseño

- El usuario aceptó simplificar la arquitectura antes de solicitar fase 3. El diseño vigente es convencional por capas. La revisión de fase 2 conserva valor histórico; la simplificación no modifica requisitos del PDF ni el contrato HTTP.
- En fase 3 se incorpora solo arranque, configuración temporal H2 en memoria, Wrapper y pruebas de infraestructura. H2 en archivo, inicialización SQL y modelo/repositorio se implementan en fase 4. La configuración temporal se sustituirá entonces; no equivale a cumplir persistencia de productos.

- No cambian rutas, estados de negocio ni campos de fase 1.
- Precio con escala superior a dos, incluido 1.000, se rechaza sin redondear. El contrato numérico OpenAPI no puede expresar por sí solo todas las restricciones de representación decimal; se explican en su descripción y se prueban en el servidor.
- Stock fuera de int32 o con token fraccionario se rechaza al decodificar como INVALID_REQUEST; stock negativo dentro del rango se rechaza como VALIDATION_ERROR.
- La garantía reactiva de CA-18 aplica al código y al acceso R2DBC de la aplicación, con la limitación interna de H2 descrita en el diseño.
- Fijación de digests de imágenes, pruebas de compatibilidad reales y medición de cobertura son tareas posteriores; no se registran como realizadas.

## Resoluciones verificadas en fase 4

- ADR-02, ADR-05, ADR-06 y ADR-08 implementadas para la capa de datos: Product inmutable con withId para ID generado, ProductRepository directo, H2 en archivo y schema.sql obligatorio e idempotente.
- H2 crea directorios de la base al abrirla; se comprobó también una carpeta anidada con espacios y #. No se añade una clase de configuración para crear directorios manualmente.
- ADR-07, parte de almacenamiento: el driver devuelve SQLState 23505 y menciona uq_products_sku ante duplicado, tanto al insertar como al reemplazar. Dos inserciones concurrentes dejan una sola fila. Traducir ese error a respuesta 409 corresponde a fase 5.
- SQLState 22001 identifica exceso de longitud/precisión y puede llegar como UncategorizedR2dbcException; 23502 identifica NOT NULL y 23513 identifica CHECK. No convertir estos errores en conflicto de SKU. La validación previa del servicio evitará estas entradas en fase 5.
- La configuración temporal en memoria de fase 3 fue sustituida. Solo el perfil test usa memoria; la prueba de reinicio usa un archivo temporal independiente de data.

## Resoluciones verificadas en fase 5

- ProductDraft, DTOs y ApiError implementados como Records. Normalización con Optional, String.strip y Locale.ROOT; infracciones de Jakarta Validation transformadas con Streams. I/O compuesto con Reactor.
- ProductService consume directamente ProductRepository. Las validaciones ocurren antes de consultar o mutar. No se añade puerto ni adaptador.
- ProductController expone las cinco operaciones. ProductWebMapper separa DTOs del modelo; ProductIdParser conserva la clasificación de ID inválido como VALIDATION_ERROR.
- Se usa Jackson estricto para rechazar campos desconocidos y coerciones. Precio 1.000 se rechaza por escala; el stock fuera de int32 falla al decodificar.
- La violación SQLState 23505 con uq_products_sku se traduce a DuplicateSkuException y 409. Otros fallos conservan su causa y devuelven 500 genérico.
- ApiErrorFactory comparte formato y Clock UTC entre RestControllerAdvice y WebExceptionHandler. 405 conserva Allow; el fallback no reescribe una respuesta ya comprometida. Estados del framework fuera del contrato, como ruta desconocida, conservan su estado con código HTTP_ERROR.
- collectList en el límite HTTP permite responder 500 antes de comenzar un listado si falla la consulta. El servicio sigue exponiendo Flux.
- La regla de cobertura no se declara completada: fase 6 añadirá pruebas unitarias específicas y el gate JaCoCo de servicios.

## Resoluciones verificadas en fase 6

- ADR-13 completada: JaCoCo exige al menos 70 % de líneas sobre todas las clases de service y subpaquetes, incluido ProductValidator. Sin exclusiones de lógica ni cambios en el código de aplicación para alterar el porcentaje.
- Maven Enforcer comprueba clases de servicios y archivo de ejecución, y JaCoCo exige al menos una línea analizable. El guardado de datos y el informe usan la misma propiedad coverage.dataFile.
- La verificación limpia ejecutó 124 pruebas y midió 48/48 líneas cubiertas en servicios (100 %).
- La prueba negativa ejecutó solo el controlador con servicio simulado, guardando los datos en un archivo nuevo: JaCoCo rechazó 0 % frente a 70 %, con salida Maven 1. El archivo jacoco.exec correcto se conservó sin cambios, comprobado mediante SHA-256.
- Una segunda prueba con un archivo de cobertura deliberadamente inexistente fue rechazada por RequireFilesExist, también con salida 1. No se borraron clases ni datos para efectuarla.
- Se mantuvo la arquitectura convencional y la regla de código sin comentarios/Javadoc. Las comprobaciones no modifican las reglas del dominio ni el contrato HTTP.

## Resoluciones verificadas en fase 7

- ADR-03: compilación, pruebas y runtime comprobados con Temurin 21.0.13.1+2-LTS en Linux/amd64. El JDK local 24 no interviene en la construcción Docker.
- Imágenes base fijas: JDK sha256:b2711c65970c1227197c29c46e669bfdbb137524e9da0e664703a140ec25a040; JRE sha256:a8bff88f760e87e0c8844f8461f807c203fd5e8f78c951c843024647e965eaf5. Tags completos en Dockerfile, metadatos en evidencias/fase7.
- Se usa el JDK oficial como builder y el Wrapper del proyecto para Maven, evitando una segunda versión Maven dependiente de otra imagen base.
- ADR-05: volumen products-service_products-data en /app/data. Se detuvo normalmente y recreó el contenedor; cambió su ID, se mantuvo el volumen y sobrevivieron todos los campos del producto.
- Contenedor final con UID/GID 10001, JRE sin compilador/Maven, healthcheck del catálogo y puerto publicado solo en 127.0.0.1. No se instala ningún paquete adicional sobre la base JRE, que ya incluye curl.
- La imagen se construye con las pruebas y el gate de cobertura activos. Linux ejecutó 124 casos correctos y midió 48/48 líneas de servicios.
- Se eliminó el producto temporal de verificación; catálogo inicial y final vacíos. El volumen se conserva y el servicio queda healthy. La base local data/products.mv.db no fue utilizada ni modificada por la verificación Docker.

## Cierre de fase 8

- README completado con arranque Docker, compilación, pruebas, reporte de cobertura, ejemplos cURL y alcance. Cuerpos JSON UTF-8 separados para evitar diferencias de escape entre shells.
- Los ejemplos se ejecutaron con curl.exe y sus archivos sin modificar en un proyecto Compose temporal, con puerto y volumen independientes. Solo se ajustaron URL e ID de respuesta; se añadieron opciones de captura de cabeceras/cuerpo para registrar la evidencia.
- La revisión final no requirió modificar código de aplicación ni el contrato HTTP. Se conservaron las pruebas ya ejecutadas sobre ese código, sin repetir suites por cambios exclusivamente documentales.
- Repositorio local preparado en main con exclusión de datos y compilados. ZIP generado desde el árbol versionado; sin publicación remota.
