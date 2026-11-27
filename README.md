# Reto técnico Java: API reactiva de productos

Microservicio de catálogo con Spring Boot 3, WebFlux y Spring Data R2DBC sobre H2. Permite crear, consultar, editar, desactivar y reactivar productos. DELETE aplica baja lógica: conserva la fila con estado=false. El listado y la consulta individual muestran productos activos.

## Ejecutar con Docker

Requiere Docker con motor Linux y Docker Compose, acceso a Docker Hub y Maven Central para la primera construcción, y el puerto 8080 disponible. No requiere Java ni Maven instalados en el host.

Desde la raíz del proyecto:

```sh
docker compose up --build --detach --wait
```

La construcción usa Maven Wrapper, compila con Java 21 y ejecuta todas las pruebas y el umbral de cobertura antes de generar la imagen. El contenedor final usa Temurin JRE 21, usuario 10001:10001 y un healthcheck HTTP sobre el catálogo. Las dos imágenes base están fijadas por versión y digest en Dockerfile.

La API queda disponible en http://localhost:8080/api/v1/products. El servicio se considera healthy cuando responde a GET y puede leer H2. El primer build descarga las imágenes y dependencias; los siguientes reutilizan la caché.

```sh
docker compose ps
docker compose logs --follow products
```

Para detener y retirar el contenedor conservando los productos:

```sh
docker compose down
```

Un nuevo up recupera los datos desde el volumen products-service_products-data, montado en /app/data. Los datos de Docker son independientes de la carpeta data local. No ejecutar varias instancias sobre el mismo archivo H2.

Para usar otro puerto en PowerShell:

```powershell
$env:APP_PORT = "8081"
docker compose up --build --detach --wait
```

El puerto interno permanece en 8080. La publicación del puerto se limita a la interfaz local 127.0.0.1.

## Verificar el despliegue

Con el servicio iniciado, desde PowerShell 7:

```powershell
.\scripts\verify-docker.ps1
```

La verificación crea un producto de prueba con SKU único, comprueba el CRUD y los errores 400/409, detiene y recrea el contenedor con el mismo volumen, valida la conservación del producto, lo desactiva, lo reactiva y finalmente lo deja inactivo. La fila de prueba permanece almacenada por diseño; no borra el volumen ni otros registros. Guarda resultados en target/deployment-verification y deja el servicio iniciado. Requiere PowerShell 7 y acceso al motor Docker y al puerto HTTP publicado.

## Requisitos de desarrollo

- JDK 21 o superior compatible con Spring Boot 3.5.16, sin funciones preview. Compilación objetivo Java 21.
- JAVA_HOME configurado o java disponible en PATH.
- Acceso a Maven Central para la primera descarga. Maven Wrapper descarga Maven 3.9.9; no requiere Maven global.

## Compilar y verificar

Windows PowerShell:

```powershell
.\mvnw.cmd clean verify
```

Linux o macOS:

```sh
sh ./mvnw clean verify
```

El comando ejecuta las pruebas unitarias, de arranque, persistencia y API, empaqueta el JAR y genera el informe JaCoCo en target/site/jacoco/index.html. La verificación falla si las clases de service y subpaquetes no alcanzan el 70 % agregado de cobertura de líneas. Incluye ProductValidator y no excluye lógica de negocio.

También se exige que existan las clases de servicios y los datos de ejecución JaCoCo; un informe vacío o una ejecución limpia sin pruebas no acredita cobertura. Usar clean verify para regenerar todas las evidencias.

Para ejecutar las pruebas sin empaquetar:

```powershell
.\mvnw.cmd test
```

test ejecuta las pruebas; el informe y la regla de cobertura se ejecutan en verify. Los archivos XML y CSV del informe están en target/site/jacoco. La verificación de entrega pasa 152 pruebas y alcanza 100 % de líneas de servicios (36/36). JaCoCo filtra automáticamente el código generado por Lombok; el mínimo obligatorio de líneas de negocio se mantiene en 70 %. Las pruebas cubren servicio, controlador con WebTestClient, persistencia H2, concurrencia, validación, baja lógica, reactivación y migración del esquema anterior.

## Ejecutar el JAR localmente

```powershell
java -jar target/products-service-0.0.1-SNAPSHOT.jar
```

Puerto predeterminado 8080, configurable con SERVER_PORT. Ejecutar desde la raíz del proyecto para mantener la ubicación de los datos: la URL predeterminada es r2dbc:h2:file:///./data/products y el archivo se crea en data/products.mv.db. data está excluida de Git. El directorio se crea automáticamente al abrir H2.

Si Docker ya está usando el puerto 8080, detener su servicio o elegir otro puerto para el JAR:

```powershell
java -jar target/products-service-0.0.1-SNAPSHOT.jar --server.port=8081
```

schema.sql se ejecuta en cada arranque con CREATE TABLE IF NOT EXISTS y ALTER TABLE ADD COLUMN IF NOT EXISTS, sin eliminar registros. Agrega estado=true y una versión interna a las bases anteriores; no borres la carpeta data ni el volumen Docker para aplicar este cambio. Un esquema ausente o con errores impide el arranque. Reiniciar la aplicación con la misma ruta conserva los productos. H2 en archivo se usa desde una sola instancia del servicio.

Las pruebas habituales usan bases H2 en memoria aisladas. La prueba de reinicio usa un directorio temporal independiente; no modifica data/products.mv.db.

GET /api/v1/products devuelve 200 y un arreglo JSON, vacío si no existen productos activos. Para detener la aplicación, usar Ctrl+C.

## API disponible

| Operación | Ruta | Resultado correcto |
|---|---|---|
| Crear | POST /api/v1/products | 201 y Location del producto. |
| Listar | GET /api/v1/products | 200, solo activos, orden por ID ascendente. |
| Consultar | GET /api/v1/products/{id} | 200 si está activo; 404 si está inactivo o no existe. |
| Reemplazar | PUT /api/v1/products/{id} | 200; no crea un ID inexistente. |
| Dar de baja por ID | DELETE /api/v1/products/{id} sin cuerpo | 204, conserva la fila con estado=false. |
| Dar de baja al editar | PUT /api/v1/products/{id} con estado=false | 200, conserva la fila y devuelve estado=false. |
| Reactivar | PUT /api/v1/products/{id} con estado=true | 200, conserva el ID y vuelve a aparecer en los GET. |

| Campo JSON | Regla |
|---|---|
| id | Solo de salida, generado por la base. Se utiliza en la ruta para GET, PUT y DELETE. |
| sku | Obligatorio, único entre activos e inactivos, 3 a 40 caracteres; letras ASCII, números o guiones. Se recorta y convierte a mayúsculas. |
| name | Obligatorio, 1 a 120 caracteres después de recortar espacios. |
| description | Opcional, hasta 1000 caracteres; omitido, vacío o null se guarda como null. |
| price | Obligatorio, BigDecimal entre 0.01 y 9999999999.99; escala máxima de dos, sin redondeo. |
| stock | Obligatorio, entero entre 0 y 2147483647. |
| estado | Booleano: true activo, false inactivo. En POST, omitido/null equivale a true; en PUT conserva el estado del activo. Reactivar exige true explícito. |

POST y PUT requieren application/json con sku, name, price y stock; description es opcional. SKU se recorta y convierte a mayúsculas; nombre y descripción se recortan. Precio positivo con hasta dos decimales, stock entero no negativo y SKU único. PUT reemplaza los datos editables y limpia la descripción si se omite. estado es booleano JSON: true o false, nunca 1 o 0. En POST, omitido o null equivale a true; en PUT, omitido o null conserva el estado. PUT requiere sku, name, price y stock también para dar de baja. DELETE permite dar de baja enviando solo el ID en la ruta, sin JSON, y devuelve 204. Un ID inexistente o ya inactivo devuelve 404; ID inválido, 400; conflicto concurrente, 409 PRODUCT_CONFLICT. Los GET muestran solo activos. Para reactivar un producto inactivo, hacer PUT al mismo ID con los datos completos y estado=true explícito; omitido, null o false sobre un inactivo devuelve 404. DELETE sigue buscando solo activos.

Se rechazan propiedades desconocidas y coerciones de tipos. Un campo inválido produce 400; ID inexistente 404; SKU duplicado 409; edición concurrente obsoleta 409 PRODUCT_CONFLICT; método no admitido 405; Content-Type no admitido 415. Un fallo inesperado devuelve 500 con mensaje genérico. Los errores contienen timestamp UTC, status, code, message, path y violations.

## Ejemplos cURL

Ejecutar desde la raíz para que se encuentren los archivos JSON de examples. En Windows usar curl.exe en lugar de curl si PowerShell tiene un alias con ese nombre. Los cuerpos se leen como archivos UTF-8 para evitar diferencias de escape de comillas entre shells.

Definir la URL en PowerShell:

```powershell
$BASE_URL = "http://localhost:8080/api/v1/products"
```

O en Bash:

```sh
BASE_URL="http://localhost:8080/api/v1/products"
```

Crear un producto, esperando 201, cuerpo con id y cabecera Location:

```sh
curl -i --request POST --header "Content-Type: application/json" --data-binary "@examples/create-product.json" "$BASE_URL"
```

Repetir ese POST antes de cambiar el SKU produce 409 SKU_ALREADY_EXISTS. Dar de baja un producto también conserva su SKU reservado. Usar el id devuelto para las operaciones siguientes; no se presupone que sea 1. Por ejemplo, si se recibió 42, definir en PowerShell:

```powershell
$PRODUCT_ID = 42
```

O en Bash:

```sh
PRODUCT_ID=42
```

Listar, esperando 200 y un arreglo ordenado por ID:

```sh
curl -i "$BASE_URL"
```

Consultar el producto, esperando 200:

```sh
curl -i "$BASE_URL/$PRODUCT_ID"
```

Reemplazar todos los campos editables, esperando 200 y el mismo ID:

```sh
curl -i --request PUT --header "Content-Type: application/json" --data-binary "@examples/replace-product.json" "$BASE_URL/$PRODUCT_ID"
```

El archivo de reemplazo cambia el SKU y omite description, por lo que la respuesta contiene description:null. PUT no crea un producto si el ID no existe.

Dar de baja enviando solo el ID, esperando 204 sin cuerpo:

```sh
curl -i --request DELETE "$BASE_URL/$PRODUCT_ID"
```

Alternativamente, dar de baja con PUT, esperando 200 y estado=false. Usar una sola alternativa por producto: una vez inactivo, la otra devuelve 404. El archivo usa el SKU y datos del ejemplo de reemplazo anterior; adapta sus valores si creaste otro producto:

```sh
curl -i --request PUT --header "Content-Type: application/json" --data-binary "@examples/deactivate-product.json" "$BASE_URL/$PRODUCT_ID"
```

Consultar el ID inactivo produce 404 PRODUCT_NOT_FOUND; la fila permanece almacenada y no aparece en el listado:

```sh
curl -i "$BASE_URL/$PRODUCT_ID"
```

Reactivar el mismo producto dado de baja, esperando 200 y estado=true. El ejemplo conserva los datos del reemplazo anterior; adaptarlos si se usa otro producto:

```sh
curl -i --request PUT --header "Content-Type: application/json" --data-binary "@examples/reactivate-product.json" "$BASE_URL/$PRODUCT_ID"
```

Después, GET por ID y listado vuelven a mostrar el producto. No hacer POST para reactivarlo: el SKU sigue reservado.

Comprobar una validación fallida, esperando 400 VALIDATION_ERROR con infracciones de price y stock:

```sh
curl -i --request POST --header "Content-Type: application/json" --data-binary "@examples/invalid-product.json" "$BASE_URL"
```

Los estados HTTP se observan con -i. Un transporte cURL exitoso no implica que el estado HTTP sea 2xx. Los ejemplos de error son intencionales; no crean productos adicionales.

## Persistencia disponible

ProductRepository extiende ReactiveCrudRepository y declara únicamente findAllByEstadoTrueOrderByIdAsc y findByIdAndEstadoTrue. Spring Data genera las consultas; no hay @Query ni SQL manual en el repositorio. POST y PUT usan save. Product es inmutable; withDraft conserva ID y versión al editar. La baja modifica estado=false mediante UPDATE, sin borrar la fila. DELETE llama a ProductService.deactivate: busca el activo y guarda product.deactivate(), preservando los demás campos y la versión. Los métodos físicos heredados solo se usan para limpiar las bases temporales de pruebas, nunca en el flujo HTTP o de negocio.

La tabla garantiza SKU único incluso entre productos inactivos, valores obligatorios, límites de tamaño, precio positivo y stock no negativo. El servicio aplica normalización y validaciones previas, incluida la escala decimal. La restricción única protege frente a solicitudes concurrentes: una creación gana y la otra devuelve 409.

## Arquitectura acordada

Controller → Service → ReactiveCrudRepository. El controlador gestiona HTTP y DTOs; el servicio aplica las reglas y compone Mono/Flux; el repositorio accede a H2 mediante R2DBC. ProductInput, ProductResponse, ApiError, ProductDraft y ValidationIssue son Records. La normalización utiliza Optional y referencias a métodos; las infracciones de validación se transforman con Stream. Se usa inyección por constructor.

El código propio no contiene comentarios ni Javadoc; las explicaciones se conservan en este README.

Lombok 1.18.46, administrado por Spring Boot, genera getters de Product mediante @Getter y constructores de ProductService, ProductValidator y ProductController mediante @RequiredArgsConstructor. Se mantiene la inyección por constructor y los campos final. El constructor @PersistenceCreator y los métodos de negocio siguen explícitos. Los DTOs y ProductDraft continúan siendo Records; Optional, Streams y Mono/Flux conservan su implementación.

Maven configura Lombok como dependencia provided y procesador de anotaciones explícito para Java 24/21. El plugin de Spring Boot lo excluye del JAR ejecutable; el runtime no necesita lombok.jar. En IntelliJ, recargar Maven y habilitar el procesamiento de anotaciones en Settings → Build, Execution, Deployment → Compiler → Annotation Processors. Para soporte de los métodos generados en el editor, instalar el complemento Lombok desde Settings → Plugins → Marketplace y reiniciar IntelliJ.

## Maven Wrapper

Los lanzadores mvnw y mvnw.cmd son scripts mínimos propios, sin comentarios explicativos. Invocan el JAR oficial Apache Maven Wrapper 3.3.4, conservado sin modificar. Su licencia y aviso se encuentran en .mvn/wrapper/LICENSE y .mvn/wrapper/NOTICE, además de dentro del JAR. La distribución Maven tiene un SHA-256 fijado en maven-wrapper.properties.

## Alcance y documentación

El catálogo tiene una sola instancia con H2 embebido. Autenticación, paginación, ventas y reservas están fuera del alcance especificado. Una versión interna con @Version evita que una edición obsoleta sobrescriba o reactive un producto dado de baja por otra solicitud. El conflicto devuelve 409 PRODUCT_CONFLICT y exige volver a consultar; version no se acepta ni se expone en los DTO. La unicidad del SKU está garantizada por la base.

El código de aplicación utiliza Reactor/R2DBC sin bloqueos explícitos ni suscripciones manuales. Las validaciones y Streams procesan datos en memoria de forma síncrona. El driver r2dbc-h2 conserva operaciones internas bloqueantes de I/O del motor H2: se usa la API reactiva exigida, sin prometer ausencia absoluta de bloqueos dentro del motor.

## Configuración local

La base usa el usuario sa y contraseña vacía para facilitar la ejecución local del reto. Son credenciales de conexión a H2, no autenticación de la API. No se presentan como una configuración de producción. Spring Boot permite sobrescribirlas con SPRING_R2DBC_USERNAME y SPRING_R2DBC_PASSWORD; cambiar la configuración de conexión no cambia por sí solo las credenciales de una base ya creada.

## Contenido de la entrega

Código, pruebas, Maven Wrapper, Dockerfile, docker-compose.yml, ejemplos JSON, script de verificación y este README. La carpeta del proyecto puede llamarse reto-tecnico-java; el identificador Maven, nombre de aplicación y proyecto Compose siguen siendo products-service.

target, data, .git, archivos de entorno y configuración del IDE se excluyen del ZIP de entrega. La base del evaluador se crea al iniciar la aplicación; no se incluyen productos personales ni archivos H2. SDD y PDF no forman parte de esta entrega.
