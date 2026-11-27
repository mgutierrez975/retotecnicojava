# Products Service

Microservicio de catálogo desarrollado por fases con documentación en [SDD](SDD/04-plan-implementacion.md).

Microservicio terminado: CRUD reactivo, validaciones, persistencia H2 por R2DBC, pruebas y ejecución Docker. Todas las fases y sus evidencias están documentadas en SDD.

## Ejecutar con Docker

Requiere Docker con motor Linux y Docker Compose, acceso a Docker Hub y Maven Central para la primera construcción, y el puerto 8080 disponible. No requiere Java ni Maven instalados en el host.

Desde la raíz del proyecto:

```sh
docker compose up --build --detach --wait
```

La construcción usa Maven Wrapper, compila con Java 21 y ejecuta las 124 pruebas y el umbral de cobertura antes de generar la imagen. El contenedor final usa Temurin JRE 21, usuario 10001:10001 y un healthcheck HTTP sobre el catálogo. Las dos imágenes base están fijadas por versión y digest en Dockerfile.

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

La verificación crea un producto temporal, prueba el CRUD y los errores 400/409, detiene y recrea el contenedor con el mismo volumen, comprueba la conservación del producto y lo elimina al finalizar correctamente. No borra el volumen ni otros registros. Guarda evidencia en SDD/evidencias/fase7 y deja el servicio iniciado. Requiere acceso al motor Docker y al puerto HTTP publicado.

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

test ejecuta las pruebas; el informe y la regla de cobertura se ejecutan en verify. Los archivos XML y CSV del informe están en target/site/jacoco. La cobertura medida en fase 6 fue 100 % de líneas de servicios (48/48), con 124 pruebas correctas. La evidencia histórica y los rechazos intencionales de la regla se conservan en [SDD](SDD/05-verificacion.md).

## Ejecutar el JAR localmente

```powershell
java -jar target/products-service-0.0.1-SNAPSHOT.jar
```

Puerto predeterminado 8080, configurable con SERVER_PORT. Ejecutar desde la raíz del proyecto para mantener la ubicación de los datos: la URL predeterminada es r2dbc:h2:file:///./data/products y el archivo se crea en data/products.mv.db. data está excluida de Git. El directorio se crea automáticamente al abrir H2.

Si Docker ya está usando el puerto 8080, detener su servicio o elegir otro puerto para el JAR:

```powershell
java -jar target/products-service-0.0.1-SNAPSHOT.jar --server.port=8081
```

schema.sql se ejecuta en cada arranque con CREATE TABLE IF NOT EXISTS, sin eliminar registros. Un esquema ausente o con errores impide el arranque. Reiniciar la aplicación con la misma ruta conserva los productos. H2 en archivo se usa desde una sola instancia del servicio.

Las pruebas habituales usan bases H2 en memoria aisladas. La prueba de reinicio usa un directorio temporal independiente; no modifica data/products.mv.db.

GET /api/v1/products devuelve 200 y un arreglo JSON, vacío si no existen registros. Para detener la aplicación, usar Ctrl+C.

## API disponible

| Operación | Ruta | Resultado correcto |
|---|---|---|
| Crear | POST /api/v1/products | 201 y Location del producto. |
| Listar | GET /api/v1/products | 200, orden por ID ascendente. |
| Consultar | GET /api/v1/products/{id} | 200. |
| Reemplazar | PUT /api/v1/products/{id} | 200; no crea un ID inexistente. |
| Eliminar | DELETE /api/v1/products/{id} | 204 sin cuerpo. |

POST y PUT requieren application/json con sku, name, price y stock; description es opcional. SKU se recorta y convierte a mayúsculas; nombre y descripción se recortan. Precio positivo con hasta dos decimales, stock entero no negativo y SKU único. PUT reemplaza todos los campos editables y limpia la descripción si se omite.

Se rechazan propiedades desconocidas y coerciones de tipos. Un campo inválido produce 400; ID inexistente 404; SKU duplicado 409; método no admitido 405; Content-Type no admitido 415. Un fallo inesperado devuelve 500 con mensaje genérico. Los errores contienen timestamp UTC, status, code, message, path y violations. Consultar el contrato completo en [SDD](SDD/01-especificacion.md).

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

Repetir ese POST antes de cambiar o eliminar el SKU produce 409 SKU_ALREADY_EXISTS. Usar el id devuelto para las operaciones siguientes; no se presupone que sea 1. Por ejemplo, si se recibió 42, definir en PowerShell:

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

Eliminar, esperando 204 sin cuerpo:

```sh
curl -i --request DELETE "$BASE_URL/$PRODUCT_ID"
```

Consultar el ID eliminado produce 404 PRODUCT_NOT_FOUND:

```sh
curl -i "$BASE_URL/$PRODUCT_ID"
```

Comprobar una validación fallida, esperando 400 VALIDATION_ERROR con infracciones de price y stock:

```sh
curl -i --request POST --header "Content-Type: application/json" --data-binary "@examples/invalid-product.json" "$BASE_URL"
```

Los estados HTTP se observan con -i. Un transporte cURL exitoso no implica que el estado HTTP sea 2xx. Los ejemplos de error son intencionales; no crean productos adicionales.

## Persistencia disponible

ProductRepository extiende ReactiveCrudRepository y permite insertar, consultar por ID, listar por ID ascendente, reemplazar y eliminar mediante SQL parametrizado. Reemplazar y eliminar devuelven filas afectadas; reemplazar no crea un ID inexistente. El modelo Product es inmutable y recibe un ID generado al insertar.

La tabla garantiza SKU único, valores obligatorios, límites de tamaño, precio positivo y stock no negativo. El servicio aplica normalización y validaciones previas, incluida la escala decimal. La restricción única protege frente a solicitudes concurrentes: una creación gana y la otra devuelve 409.

## Arquitectura acordada

Controller → Service → ReactiveCrudRepository. DTOs con Records, modelo persistente y validaciones de negocio definidos en [el diseño](SDD/02-diseno.md). Responsabilidades separadas e inyección por constructor.

El código propio no contiene comentarios ni Javadoc. Las explicaciones se conservan aquí y en SDD.

## Maven Wrapper

Los lanzadores mvnw y mvnw.cmd son scripts mínimos propios, sin comentarios explicativos. Invocan el JAR oficial Apache Maven Wrapper 3.3.4, conservado sin modificar. Su licencia y aviso se encuentran en .mvn/wrapper/LICENSE y .mvn/wrapper/NOTICE, además de dentro del JAR. La distribución Maven tiene un SHA-256 fijado en maven-wrapper.properties.

## Alcance y documentación

El catálogo tiene una sola instancia con H2 embebido. Autenticación, paginación, ventas, reservas y control optimista de versiones están fuera del alcance especificado. Las actualizaciones concurrentes conservan la última escritura completada; la unicidad del SKU está garantizada por la base.

El código de aplicación utiliza Reactor/R2DBC sin bloqueos explícitos. El driver r2dbc-h2 conserva limitaciones internas de I/O del motor H2, documentadas en [el diseño](SDD/02-diseno.md); se mantiene el stack exigido por el reto.

- [Especificación y criterios de aceptación](SDD/01-especificacion.md).
- [Diseño técnico](SDD/02-diseno.md) y [decisiones](SDD/03-decisiones.md).
- [Contrato OpenAPI](SDD/openapi.json).
- [Verificación y evidencias](SDD/05-verificacion.md).
- [Matriz de cumplimiento](SDD/06-matriz-cumplimiento.md).
- [Entrega y revisión final](SDD/07-entrega.md).

El código fuente y SDD se entregan juntos. target, data, archivos de entorno y configuración de IDE quedan fuera del repositorio y del paquete de entrega. El PDF original se conserva dentro de SDD como fuente del reto.
