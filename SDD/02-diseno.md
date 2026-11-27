# Diseño técnico

Estado: diseño simplificado acordado antes de fase 3, implementado y verificado hasta el despliegue Docker de fase 7; revisión final de entrega completada en fase 8.
Fecha: 26 de noviembre de 2026, America/Lima.
Entradas: 01-especificacion.md, openapi.json y 06-matriz-cumplimiento.md.

## 1. Arquitectura y responsabilidades

Un único servicio Spring Boot con estructura convencional Controller → Service → ReactiveCrudRepository, acordada con el usuario antes de fase 3. No se añaden puertos, adaptadores, módulos Maven, buses de eventos ni interfaces para cada clase. Inyección por constructor; dependencias finales; sin Lombok ni generación de mappers.

```mermaid
flowchart LR
    HTTP[Cliente HTTP] --> WEB[ProductController]
    WEB --> SERVICE[ProductService]
    SERVICE --> VALIDATION[ProductValidator]
    SERVICE --> REPOSITORY[ProductRepository]
    REPOSITORY --> DB[(H2 por R2DBC)]
    WEB --> ERRORS[Errores HTTP uniformes]
```

El servicio consume directamente el repositorio reactivo de Spring Data. Las señales de datos y errores regresan por el mismo flujo reactivo. El SQL parametrizado se declara en el repositorio, no en el controlador o servicio.

| Paquete bajo `com.challenge.products` | Componentes previstos | Responsabilidad |
|---|---|---|
| raíz | ProductsApplication | Arranque y escaneo de componentes. |
| model | Product, ProductDraft y ValidationIssue | Product es el modelo persistente con anotaciones Spring Data; ProductDraft contiene datos normalizados y validaciones Jakarta. Sin dependencias HTTP. |
| service | ProductService, ProductValidator | Casos de uso, validación, prioridad de errores y composición de Mono/Flux. |
| repository | ProductRepository | Interfaz ReactiveCrudRepository<Product, Long>, consultas ordenadas y mutaciones parametrizadas. |
| controller | ProductController, ProductWebMapper, ProductIdParser | HTTP, decodificación y conversión entre DTOs y modelo. |
| dto | ProductInput, ProductResponse y ApiError | Records para contratos JSON, separados del modelo persistente. |
| exception | Excepciones de negocio, ApiExceptionHandler, ApiErrorFactory, ApiErrorWebExceptionHandler | Significado de errores y su formato HTTP uniforme, incluidos errores previos al controlador. |
| config | JsonConfiguration, ClockConfiguration | JSON estricto y reloj UTC inyectable. |

Product será una clase simple de persistencia con Long id nullable y anotaciones Spring Data. ProductDraft, ProductInput, ProductResponse, ValidationIssue y ApiError serán Records. Se elimina el modelo persistente duplicado ProductEntity y su mapper adicional. ProductDraft usa anotaciones Jakarta Validation, sin incorporar HTTP o persistencia.

No se utilizará una interfaz ProductService con una única implementación. Para las pruebas unitarias del servicio, Mockito simulará ProductRepository directamente. Esta estructura sigue separando HTTP, negocio y acceso a datos, con menos clases para el alcance del reto.

## 2. Contratos internos

| ProductService | Resultado | Conducta |
|---|---|---|
| create(ProductDraft draft) | Mono<Product> | Validar, insertar y devolver producto con ID. |
| findAll() | Flux<Product> | Listar en orden de ID ascendente. |
| findById(long id) | Mono<Product> | Validar ID y convertir ausencia en ProductNotFoundException. |
| replace(long id, ProductDraft draft) | Mono<Product> | Validar, comprobar existencia, reemplazar sin upsert y devolver valores escritos. |
| delete(long id) | Mono<Void> | Validar ID, borrar, convertir cero filas afectadas en ausencia. |

| ProductRepository | Resultado | Semántica |
|---|---|---|
| save(Product product) | Mono<Product> | Usado para insertar Product con ID null y devolver su ID generado. |
| findAllByOrderByIdAsc() | Flux<Product> | Consulta con ORDER BY id ASC. |
| findById(long id) | Mono<Product> | Mono vacío si no existe. |
| replaceById(id, sku, name, description, price, stock) | Mono<Integer> | UPDATE por ID de todos los campos editables; número de filas afectadas. Nunca INSERT. |
| deleteProductById(long id) | Mono<Integer> | DELETE por ID; número de filas eliminadas. |

Los métodos del repositorio no devuelven null. ProductValidator usa Jakarta Validator y convierte las infracciones en ProductValidationException con List<ValidationIssue>. Las validaciones y errores de negocio se producen dentro de Mono.defer para mantener el contrato reactivo y hacer verificable la ausencia de escrituras tras una entrada inválida.

El controlador usa Mono<ProductInput> para cuerpos, mapea a ProductDraft y delega. El ID de ruta se recibe como String y ProductIdParser lo convierte a long, clasificando formato, rango y signo como VALIDATION_ERROR con field id. Así no se confunde un ID ilegible con un JSON ilegible.

Para el listado, servicio y persistencia exponen Flux. El controlador transforma y reúne los resultados con collectList antes de responder: 200 siempre contiene un arreglo JSON, incluido [], y un error de lectura puede convertirse en 500 antes de iniciar la respuesta. Es una colección completa en memoria, coherente con el catálogo acotado sin paginación definido en fase 1; no se presenta como streaming HTTP.

## 3. Normalización y validación

ProductInput conserva los datos decodificados. ProductDraft normaliza en su constructor: String.strip para espacios exteriores, SKU en mayúsculas con Locale.ROOT y descripción en blanco convertida en null. Preserva null para que la validación pueda distinguirlo de un valor válido. Optional es apropiado para esa normalización nullable, sin I/O. Streams se usan para transformar las infracciones ya disponibles en memoria. Reactor compone las operaciones de persistencia.

| Campo de ProductDraft | Validación prevista |
|---|---|
| sku | NotBlank, Size 3..40, Pattern `[A-Z0-9-]{3,40}`. |
| name | NotBlank y Size máximo 120. |
| description | Size máximo 1000; null permitido. |
| price | NotNull, DecimalMin 0.01, DecimalMax 9999999999.99, Digits integer=10 y fraction=2. |
| stock | Integer, NotNull y Min 0; el decodificador rechaza fuera de int32 y fracciones. |

No hay redondeo previo a validar el precio. Un número como 1.000 supera la escala permitida aunque su valor matemático equivalga a 1; el OpenAPI expresa el múltiplo de 0.01 y la restricción de escala se completa con la descripción y Jakarta Validation. Los límites de int32 desbordados durante decodificación se clasifican como INVALID_REQUEST; los números negativos que caben en Integer se clasifican como VALIDATION_ERROR.

Configurar Jackson: FAIL_ON_UNKNOWN_PROPERTIES activado, ACCEPT_FLOAT_AS_INT desactivado y coerciones string-a-número, número-a-string y boolean-a-string desactivadas para los tipos usados. Verificar también strings vacíos. Campos numéricos usan wrappers para que ausente o null no se conviertan en cero. Mantener description en la salida incluso si es null.

Orden en POST: decodificar JSON, normalizar y validar, escribir. Orden en PUT: decodificar, normalizar y validar cuerpo e ID, comprobar existencia, escribir. Nunca consultar la base si falló validación. No se depende del orden de las infracciones en una respuesta.

## 4. Modelo relacional

Una tabla products, sin relaciones ni tablas auxiliares. No se persisten DTO HTTP. DDL implementado en src/main/resources/schema.sql desde fase 4:

```sql
CREATE TABLE IF NOT EXISTS products (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    sku VARCHAR(40) NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000),
    price DECIMAL(12, 2) NOT NULL,
    stock INTEGER NOT NULL,
    CONSTRAINT uq_products_sku UNIQUE (sku),
    CONSTRAINT ck_products_price CHECK (price >= 0.01),
    CONSTRAINT ck_products_stock CHECK (stock >= 0)
);
```

La validación de escala ocurre antes de insertar: DECIMAL puede ajustar valores y no sustituye esa validación. El precio máximo deriva de DECIMAL(12,2). SKU se escribe siempre normalizado; la restricción UNIQUE es la garantía final ante concurrencia. La API no permite insertar IDs ni datos sin pasar por los casos de uso. No se promete protección frente a escrituras manuales externas a H2.

ProductRepository extenderá ReactiveCrudRepository<Product, Long>. Usará save únicamente para insertar un producto con ID null; lectura por ID, consulta derivada ordenada y consultas explícitas @Query + @Modifying para UPDATE y DELETE, devolviendo Mono<Integer> con filas afectadas. SQL con parámetros enlazados, sin concatenar datos del usuario. En replace se actualizan sku, name, description, price y stock en una sola sentencia. Los null de descripción se enlazan como null tipado.

## 5. Concurrencia y atomicidad

- Crear: INSERT y restricción uq_products_sku. No usar existsBySku seguido de save como garantía de unicidad. Dos intentos concurrentes producen una inserción y un conflicto.
- Reemplazar: validar y leer primero para respetar la prioridad de 404. Después UPDATE WHERE id = :id. Cero filas afectadas significa que el producto desapareció entre lectura y escritura y devuelve 404. Una fila afectada devuelve Product con ID y valores enviados normalizados. No releer para construir la respuesta, porque podría recoger una actualización posterior de otro cliente.
- Dos PUT sobre el mismo producto siguen la política de última escritura completada; no hay @Version, ETag ni bloqueo optimista.
- Eliminar: una única sentencia DELETE. Su contador distingue 204 de 404, incluso con dos DELETE concurrentes.
- Cada mutación contiene una sola sentencia SQL y usa su atomicidad; no se añade una transacción reactiva para la lectura previa de PUT. Ninguna regla exige una instantánea entre esa lectura y la escritura. El UPDATE no puede recrear el registro.
- Si en el futuro un caso de uso necesita varias escrituras atómicas, deberá introducirse R2dbcTransactionManager y TransactionalOperator antes de implementarlo. No mezclar una transacción JDBC con Reactor.

ProductService traduce exclusivamente la violación de unicidad de SKU a DuplicateSkuException al componer la operación del repositorio. Un método privado clasifica la cadena de causas R2DBC: SQLState 23505 y marcador de la restricción uq_products_sku, incluido su índice H2 derivado, comparado sin distinguir mayúsculas. Se verificará con el driver real en fase 4/6. Cualquier error de integridad no reconocido conserva su causa y acaba en 500; no mapear toda DataIntegrityViolationException a 409. El mensaje SQL puede inspeccionarse internamente, pero nunca se devuelve al cliente.

## 6. Errores HTTP

ApiErrorFactory centraliza la construcción: Clock UTC inyectado, estado, código, mensaje, ruta sin query y violations siempre presente. ApiExceptionHandler usa RestControllerAdvice para errores de negocio y validación originados en controladores. ApiErrorWebExceptionHandler cubre errores de selección de ruta/método o media type que no lleguen al advice, con prioridad anterior al manejador por defecto. Ambos comparten la misma fábrica y no vuelven a escribir una respuesta ya comprometida.

| Origen | Resultado |
|---|---|
| ProductValidationException o ID inválido | 400 VALIDATION_ERROR con infracciones. |
| JSON ilegible, tipos, desconocidos o cuerpo vacío | 400 INVALID_REQUEST, violations vacío. |
| ProductNotFoundException | 404 PRODUCT_NOT_FOUND. |
| DuplicateSkuException | 409 SKU_ALREADY_EXISTS. |
| Método no admitido | 405 METHOD_NOT_ALLOWED, conservar Allow. |
| Tipo de contenido no admitido | 415 UNSUPPORTED_MEDIA_TYPE. |
| Fallo inesperado | 500 INTERNAL_ERROR, mensaje genérico. |

Los manejadores deben conservar el estado de otros errores HTTP del framework fuera de este contrato, sin convertirlos indiscriminadamente en 500. Rutas desconocidas y negociación Accept incompatible quedan fuera de los criterios del catálogo. Los tests de 405 y 415 se ejecutarán con el contexto WebFlux completo, porque un controlador aislado podría no demostrar la cobertura previa al handler.

No usar onErrorResume para devolver éxito ante fallos. Registrar el error inesperado en el servidor; el cuerpo de error nunca incluye stack trace, SQL ni valores de configuración.

## 7. Configuración y ciclo de vida

| Entorno | Configuración diseñada |
|---|---|
| Desarrollo local | server.port=8080; URL r2dbc:h2:file:///./data/products; base relativa al directorio de trabajo del proyecto. |
| Docker | Misma ruta relativa; WORKDIR /app, volumen products-data montado en /app/data, puerto 8080. Una sola instancia del servicio. |
| Tests de repositorio y API | r2dbc:h2:mem:/// con nombre único por contexto; esquema idéntico y aislamiento entre pruebas. |
| Prueba de reinicio | Directorio temporal independiente y H2 en archivo, cerrando el contexto/conexiones antes de abrirlo de nuevo. |

spring.sql.init.mode=always, spring.sql.init.schema-locations=classpath:schema.sql y spring.sql.init.continue-on-error=false. Un único mecanismo de inicialización; sin Flyway, Liquibase ni Hibernate. El archivo debe existir o el arranque falla. CREATE TABLE IF NOT EXISTS permite reiniciar sin borrar datos; no implementa migraciones de un esquema antiguo.

En local H2 crea el directorio data al abrir el archivo durante la inicialización del esquema; no se agrega un componente propio de I/O de archivos. En Docker se crea el directorio con permisos para el usuario no root de la imagen. Esa preparación pertenece al ciclo de vida, no a las peticiones HTTP. Una sola JVM accede al archivo; no escalar réplicas compartiendo el volumen ni levantar H2 Console por JDBC.

Cerrar conexiones y pool al apagar. No usar DB_CLOSE_DELAY=-1 en el perfil de archivos; solo si resulta necesario para mantener viva una base en memoria durante una prueba. El volumen se conserva con docker compose down; down -v es una operación explícita de limpieza y debe documentarse como eliminación de datos.

No añadir Actuator ni Swagger UI para esta fase. El contrato estático se conserva en SDD; la disponibilidad se comprobará mediante GET de productos. Configuración del despliegue por variables como SERVER_PORT y SPRING_R2DBC_URL, sin secretos en archivos versionados.

## 8. Versiones y construcción previstas

| Elemento | Decisión |
|---|---|
| Coordenadas | com.challenge:products-service:0.0.1-SNAPSHOT, un solo módulo. |
| Java | release 21 sin preview. Compilación local con JDK 24 instalado; build y runtime Docker con Java 21. |
| Spring Boot | 3.5.16, versión estable de la línea 3.x consultada para el diseño. La resolución y compilación se comprobarán en fase 3; no reutilizar silenciosamente la prueba 3.5.7 como evidencia de esta versión. |
| Spring Data, Reactor, H2, R2DBC, JUnit y Mockito | Versiones administradas por el BOM de Boot 3.5.16. No sobrescribir por separado. Registrar dependency:tree en fase 3. |
| Maven | Wrapper con distribución 3.9.9, para no depender del Maven instalado en IntelliJ. Versionar mvnw, mvnw.cmd y .mvn/wrapper. |
| JaCoCo | 0.8.14. prepare-agent, report y check integrados al ciclo Maven. |
| Docker | Build multietapa Maven + JDK 21, runtime Eclipse Temurin JRE 21, usuario sin privilegios. Fijar tags completos y digest de imágenes cuando se preparen y prueben en fase 7. |

Dependencias directas previstas: spring-boot-starter-webflux, spring-boot-starter-data-r2dbc, spring-boot-starter-validation y r2dbc-h2; para tests spring-boot-starter-test y reactor-test. No añadir starter-web, JPA, JDBC, Lombok ni otra base de datos.

Conservar el agente JaCoCo al configurar el agente explícito de Mockito en Surefire, mediante argLine combinado con evaluación tardía. No silenciar avisos globales de la JVM como sustituto de configurar el agente. Build general: Maven Wrapper clean verify. El empaquetado ejecutable se hace con spring-boot-maven-plugin.

## 9. Estrategia de pruebas y cobertura

| Nivel | Enfoque | Criterios principales |
|---|---|---|
| Normalización y validación | Datos límite, null, espacios, Locale.ROOT, Unicode y escala decimal. | CA-02, CA-09 a CA-12. |
| Servicio | JUnit 5, ProductRepository con Mockito, StepVerifier y verificación de que no se escribe ante errores. | CA-01 a CA-08, CA-14, CA-17, CA-19. |
| Persistencia | DataR2dbcTest con repositorio real, esquema, IDs generados, orden, filas afectadas y restricción de unicidad. | CA-03, CA-04, CA-07, CA-08, CA-15 a CA-17. |
| Controladores | WebFluxTest, servicio simulado y WebTestClient para contratos, cabeceras y JSON estricto. | CA-01 a CA-13. |
| API integrada | SpringBootTest con WebTestClient y H2 real. Errores previos al controlador; dos POST concurrentes al mismo SKU, sin sleeps. | CA-13, CA-16, CA-18, CA-19. |
| Persistencia entre reinicios | Dos contextos secuenciales y el mismo archivo temporal; prueba Compose con recreación y mismo volumen en fase 7. | CA-15. |
| Construcción y entrega | verify, informe JaCoCo, Docker y ejemplos del README. | CA-20 a CA-22. |

Usar tiempos máximos en StepVerifier. Aislar pruebas que limpian tablas para que no interfieran con la prueba concurrente. Las aserciones de JSON no dependen del orden de claves ni de ceros finales del precio. Sí comprobar que description:null esté presente, que 204 no tenga cuerpo y que Location sea utilizable.

Para el umbral, analizar todas las clases dentro de com.challenge.products.service y subpaquetes, sin exclusiones de validadores o lógica. JaCoCo check: elemento BUNDLE con includes de las clases de ese paquete, contador LINE, valor COVEREDRATIO, mínimo 0.70 y haltOnFailure=true. El informe general puede incluir todas las capas; no confundir su porcentaje total con el umbral de servicios. Verificar que servicio y datos de ejecución existan para no dar por válido un reporte vacío.

Implementado en fase 6: Maven Enforcer 3.5.0, versión administrada por el parent, verifica en verify que existan coverage.dataFile, ProductService.class y ProductValidator.class. Después se genera el informe general y JaCoCo check analiza solamente com/challenge/products/service/**, sin excludes. Una segunda condición LINE/TOTALCOUNT mínimo 1 impide aceptar un conjunto analizado vacío. El umbral de porcentaje continúa fijo en 0.70. coverage.dataFile permite aislar las pruebas negativas sin cambiar ese umbral ni los datos normales.

Todas las pruebas automáticas se integrarán en Surefire durante test para mantener un solo comando verify; no se introduce un segundo ciclo de cobertura. La prueba manual de persistencia Compose y consumo cURL complementará esas pruebas, sin reemplazarlas.

## 10. Límite de reactividad del stack obligatorio

La aplicación usa WebFlux, Reactor y R2DBC de extremo a extremo y no agrega JDBC, esperas activas ni bloqueos explícitos en sus caminos de petición. Sin embargo, la documentación del driver r2dbc-h2 aclara que internamente H2 tiene operaciones bloqueantes de archivos y red. Por tanto, no se promete ausencia absoluta de bloqueo dentro del motor H2. Se conserva H2 porque lo exige el reto; no se sustituye por otra base ni se intenta demostrar una garantía imposible con BlockHound.

La aceptación CA-18 verifica nuestro código, sus dependencias y el uso de R2DBC; esta salvedad documenta un límite del motor y no autoriza block() ni I/O de archivos dentro de los handlers. No se añaden benchmarks ni garantías de latencia sin requisitos.

## 11. Fuentes técnicas consultadas

- [Requisitos de Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html): compatibilidad de Java y Maven.
- [BOM de Spring Boot 3.5.16](https://github.com/spring-projects/spring-boot/blob/v3.5.16/spring-boot-project/spring-boot-dependencies/build.gradle): gestión de dependencias del diseño.
- [Inicialización de bases en Boot 3.5](https://docs.spring.io/spring-boot/3.5/how-to/data-initialization.html): schema.sql, modo always y fail-fast.
- [Consultas R2DBC de Spring Data 3.5](https://docs.spring.io/spring-data/relational/reference/3.5/r2dbc/query-methods.html): consultas y contadores de filas afectadas.
- [Driver R2DBC de H2](https://github.com/r2dbc/r2dbc-h2/blob/main/README.adoc): archivo/memoria, compatibilidad y límite de bloqueo interno.
- [Configuración de jacoco:check](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html): alcance del análisis, contador y umbral.

La documentación de ramas móviles puede cambiar. La resolución exacta del BOM, los agentes y los bindings de SQL se verificará ejecutando el proyecto en las fases correspondientes.

## 12. Despliegue implementado en fase 7

- Dockerfile multietapa: build desde Temurin 21.0.13.1_2-jdk-jammy y runtime desde 21.0.13.1_2-jre-jammy. Ambos fijados mediante digest SHA-256.
- La etapa build usa el mismo Maven Wrapper 3.9.9 y ejecuta clean verify completo. Caché BuildKit de /root/.m2 para dependencias, sin copiar Maven o JDK al runtime.
- La imagen final contiene el JAR en /app, ejecuta Java como PID 1 con usuario/grupo 10001 y conserva /app/data con permisos para ese usuario. Sin fuentes, javac o mvn.
- HEALTHCHECK con curl incluido en la base JRE: GET /api/v1/products, timeout de 3 segundos, intervalo de 10 segundos y período inicial de 20 segundos. No se agrega un endpoint de infraestructura ni Actuator.
- docker-compose.yml define un solo servicio products, puerto local configurable con APP_PORT, puerto interno fijo 8080 y volumen products-data. No hay contenedor de base de datos separado.
- Compose espera estado healthy. stop_grace_period=30s y entrada exec de Java permiten SIGTERM y cierre normal de Spring; el log de la prueba confirma graceful shutdown completo.
- .dockerignore limita el contexto a pom.xml, mvnw, Wrapper, src y Dockerfile. No incluye target, datos, SDD, archivos de entorno ni metadatos Git.
- scripts/verify-docker.ps1 permite reproducir la prueba de datos entre contenedores distintos con el mismo volumen. Es una herramienta de verificación desde PowerShell 7, no forma parte de la imagen ni del arranque normal.
- Verificado en linux/amd64 sobre Docker Desktop: 124 pruebas y 100 % de líneas en servicios. Otras arquitecturas no se declaran verificadas.
