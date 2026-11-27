# Especificación del microservicio reactivo

Estado: especificación implementada y verificada; fases 0 a 8 completadas. Resultado final y paquete descritos en 07-entrega.md.
Fecha: 26 de noviembre de 2026, America/Lima.

## 1. Fuentes y alcance de las decisiones

La fuente obligatoria es `Challenge Técnico_ Backend Java Developer (Reactive Edition).pdf`, conservada en esta carpeta. Sus requisitos se identifican con el prefijo PDF en la matriz de cumplimiento.

El usuario solicita SDD como carpeta de documentación y código sin comentarios ni Javadoc. Estas instrucciones son adicionales al PDF.

El PDF permite elegir el dominio y no define campos, rutas, validaciones, moneda, formato de errores, orden de listado ni modalidad de almacenamiento H2. Las decisiones de esta especificación completan esas omisiones; no se atribuyen al evaluador ni se presentan como elecciones expresamente aprobadas por el usuario. Son revisables antes de implementar.

Se adopta gestión de productos como dominio de trabajo, siguiendo la propuesta previa. No existen bloqueos para especificarlo ni dependencias de sistemas externos.

## 2. Objetivo y límites

Gestionar un catálogo mediante cinco operaciones HTTP: crear, listar, consultar por identificador, reemplazar y eliminar productos. El acceso HTTP, el procesamiento del negocio y la persistencia deben formar flujos reactivos no bloqueantes.

Incluido: validación, unicidad de SKU, persistencia H2 por R2DBC, errores uniformes, pruebas, cobertura, contenedores y documentación.

Fuera del alcance: autenticación, autorización, interfaz gráfica, categorías, pedidos, movimientos de inventario, reservas de stock, impuestos, descuentos, conversiones monetarias, búsqueda, paginación, borrado lógico y control de versiones mediante ETag. No se agregan servicios de infraestructura externos.

El stock es un dato administrado por el CRUD; no representa una operación de venta. Las actualizaciones concurrentes no ofrecen control optimista: se conserva la última escritura completada. La unicidad de SKU sí debe mantenerse incluso con solicitudes concurrentes.

## 3. Modelo observable

| Campo | Tipo JSON | Reglas |
|---|---|---|
| id | integer, int64 | Generado por el sistema, mayor que cero, solo de salida. No se acepta en solicitudes de creación o reemplazo. |
| sku | string | Obligatorio. Después de quitar espacios exteriores y convertir a mayúsculas con reglas independientes del idioma: entre 3 y 40 caracteres, patrón `[A-Z0-9-]{3,40}`. Único. |
| name | string | Obligatorio. Quitar espacios exteriores; longitud final entre 1 y 120 caracteres. Conservar mayúsculas, acentos y espacios interiores. |
| description | string o null | Opcional. Quitar espacios exteriores; máximo 1000 caracteres tras normalización. Ausente, null o vacío se almacena y devuelve como null. |
| price | number decimal | Obligatorio, entre 0.01 y 9999999999.99. Hasta dos posiciones decimales, sin redondeo implícito. Usar BigDecimal en el dominio. |
| stock | integer, int32 | Obligatorio, entre 0 y 2147483647. No aceptar fracciones ni cadenas de texto como números. |

El precio pertenece a una única unidad monetaria convencional del catálogo. No se agrega campo de moneda ni lógica de conversión. La representación JSON no garantiza ceros finales: 25.5 y 25.50 expresan el mismo importe.

SKU y nombre se validan después de normalizar. El SKU admite letras ASCII, dígitos y guiones; no admite espacios interiores ni otros signos. Precio y stock no admiten coerción desde strings. Todos los campos obligatorios rechazan null. No se aceptan propiedades desconocidas.

Las longitudes de texto se miden en unidades UTF-16 de Java, de forma consistente con las validaciones y la persistencia elegidas posteriormente. No se normalizan caracteres Unicode adicionales.

## 4. Reglas de negocio

| ID | Regla |
|---|---|
| RN-01 | Cada producto tiene un identificador generado, estable e independiente de su SKU. |
| RN-02 | Dos productos no pueden compartir el SKU normalizado. La regla también aplica ante concurrencia. |
| RN-03 | El SKU puede cambiar mediante PUT si el nuevo valor no pertenece a otro producto. Conservar el propio SKU es válido. |
| RN-04 | PUT reemplaza todos los campos editables; description omitida se convierte en null. No crea productos si el ID no existe. |
| RN-05 | El borrado es físico. Consultar, reemplazar o eliminar un producto inexistente devuelve 404. |
| RN-06 | Una operación inválida o fallida no deja cambios parciales en el producto. |
| RN-07 | Listar devuelve todos los productos ordenados por id ascendente; un catálogo vacío devuelve un arreglo vacío. |
| RN-08 | Los productos sobreviven al reinicio normal de la aplicación y a recrear el contenedor usando el mismo volumen. Eliminar explícitamente el volumen puede eliminar los datos. |

## 5. Contrato HTTP

Base: `/api/v1/products`. Cuerpos JSON en solicitudes y respuestas con contenido: `application/json`.
El contrato legible por herramientas se encuentra en `openapi.json`.

| Operación | Método y ruta | Solicitud | Respuesta correcta | Errores previstos |
|---|---|---|---|---|
| Crear | POST /api/v1/products | ProductInput | 201, Product y cabecera Location con `/api/v1/products/{id}` | 400, 409, 415, 500 |
| Listar | GET /api/v1/products | Sin cuerpo | 200, arreglo de Product | 500 |
| Consultar | GET /api/v1/products/{id} | ID positivo int64 | 200, Product | 400, 404, 500 |
| Reemplazar | PUT /api/v1/products/{id} | ID positivo int64 y ProductInput completo | 200, Product actualizado | 400, 404, 409, 415, 500 |
| Eliminar | DELETE /api/v1/products/{id} | ID positivo int64 | 204, sin cuerpo | 400, 404, 500 |

Un método no admitido para una ruta conocida devuelve 405. Un Content-Type distinto de application/json en POST o PUT devuelve 415. El cuerpo vacío, JSON mal formado, propiedades desconocidas, tipos incorrectos o un ID fuera de rango producen 400. Las rutas no definidas quedan fuera del contrato de negocio.

La validación sintáctica y de campos ocurre antes de buscar el producto o comprobar unicidad. Para un PUT con cuerpo válido: verificar existencia antes de resolver un conflicto de SKU. Si varias infracciones de campos coinciden, la respuesta puede incluirlas todas; el cliente no debe depender de su orden.

Ejemplo de ProductInput:

```json
{
  "sku": "TEC-001",
  "name": "Teclado mecánico",
  "description": "Distribución en español",
  "price": 249.90,
  "stock": 10
}
```

Product contiene los mismos cinco campos más id. description siempre aparece, incluso cuando es null. Los cuerpos de entrada de POST y PUT usan el mismo esquema. No se implementa PATCH.

## 6. Contrato de errores

| Campo | Contenido |
|---|---|
| timestamp | Instante UTC con formato ISO 8601. |
| status | Estado HTTP numérico, igual al estado de la respuesta. |
| code | Identificador estable de la categoría del error. |
| message | Descripción legible en español; el cliente debe usar code para decisiones automáticas. |
| path | Ruta de la solicitud, sin parámetros de consulta. |
| violations | Arreglo de objetos field y message. Vacío cuando no hay infracciones asociadas a campos. |

| Estado | code | Situación |
|---|---|---|
| 400 | VALIDATION_ERROR | Campos o ID que incumplen reglas. Para ID, usar field igual a id. |
| 400 | INVALID_REQUEST | Cuerpo vacío, JSON ilegible, propiedad desconocida o tipos incompatibles. violations vacío. |
| 404 | PRODUCT_NOT_FOUND | ID válido sin producto correspondiente. |
| 409 | SKU_ALREADY_EXISTS | SKU normalizado perteneciente a otro producto. |
| 405 | METHOD_NOT_ALLOWED | Método HTTP no admitido para una ruta conocida. Incluir Allow. |
| 415 | UNSUPPORTED_MEDIA_TYPE | Tipo de contenido de entrada no admitido. |
| 500 | INTERNAL_ERROR | Fallo inesperado, incluida persistencia no disponible. Mensaje genérico. |

No devolver stack traces, SQL, nombres de tablas, rutas locales ni detalles internos en errores. Los errores se propagan y traducen dentro de la cadena reactiva; no se convierten en éxitos vacíos.

```json
{
  "timestamp": "2026-11-26T17:00:00Z",
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "La solicitud contiene valores inválidos",
  "path": "/api/v1/products",
  "violations": [
    { "field": "price", "message": "Debe ser mayor o igual que 0.01" }
  ]
}
```

## 7. Requisitos técnicos y de calidad

- RT-01: Java 17 o superior, Records para contratos y APIs funcionales. El entorno actual tiene JDK 24; la selección final de compilación y runtime se documentará en fase 2/3.
- RT-02: Spring Boot 3.x y Spring WebFlux. Mono para resultados individuales y terminaciones; Flux para el listado desde negocio y persistencia. El JSON del listado es un arreglo, no SSE ni NDJSON.
- RT-03: Spring Data R2DBC y driver R2DBC de H2. No usar JPA ni JDBC para operaciones del servicio. H2 en archivo y volumen para cumplir RN-08.
- RT-04: schema.sql crea automáticamente las tablas al iniciar. Debe permitir reinicios sin eliminar los datos existentes.
- RT-05: Sin block(), blockFirst(), blockLast(), toFuture().get(), join(), Thread.sleep() ni subscribe() manual en las rutas de procesamiento. La suscripción HTTP corresponde al framework. No desplazar JDBC a otro scheduler como sustituto de R2DBC.
- RT-06: Usar lambdas y composición funcional; Streams y Optional solo donde apliquen, para transformaciones síncronas de datos ya disponibles. No sustituir la composición de Mono/Flux ni realizar I/O dentro de un Stream.
- RT-07: Manejo uniforme de errores compatible con WebFlux.
- RT-08: Pruebas de servicios con JUnit 5, Mockito y StepVerifier. Controladores con WebTestClient. Pruebas de persistencia con H2/R2DBC para comprobar inicialización y restricciones.
- RT-09: JaCoCo con mínimo del 70 % de cobertura de líneas en el conjunto de clases de servicios. La verificación del build debe fallar por debajo del umbral. La métrica de líneas es una decisión del proyecto: el PDF no especifica contador. No excluir lógica de negocio para alcanzar el mínimo.
- RT-10: Dockerfile y docker-compose.yml permiten construir y ejecutar todo con un comando documentado. No se requiere un contenedor de base de datos separado para H2 embebido.
- RT-11: Código limpio, responsabilidades claras y principios SOLID. Sin comentarios ni Javadoc por instrucción del usuario; documentación en SDD y README.
- RT-12: README explica compilación, ejecución Docker, pruebas, generación y ubicación del informe de cobertura y ejemplos cURL de las cinco operaciones.
- RT-13: Solo configuración local de demostración; sin secretos versionados. El PDF no fija SLA, carga objetivo ni mediciones de rendimiento, por lo que no se inventan umbrales de latencia.

## 8. Criterios de aceptación

| ID | Escenario y resultado verificable |
|---|---|
| CA-01 | Con entrada válida, POST devuelve 201, ID positivo generado, valores normalizados y Location que permite recuperar el producto. |
| CA-02 | sku ` tec-001 ` se normaliza a `TEC-001`; name se recorta; description ausente, null o en blanco devuelve null. |
| CA-03 | Crear un SKU equivalente tras normalización devuelve 409 y no crea otra fila. |
| CA-04 | GET de colección vacía devuelve 200 y []; con datos devuelve todos, ordenados por ID ascendente. |
| CA-05 | GET con ID existente devuelve 200 y el producto completo; un ID positivo inexistente devuelve 404. |
| CA-06 | PUT de un producto existente devuelve 200, conserva ID y reemplaza campos. Description omitida borra la descripción previa. Mantener el propio SKU es válido. |
| CA-07 | PUT a ID inexistente con cuerpo válido devuelve 404 y no crea datos. Cambiar el SKU por uno de otro producto devuelve 409 sin alterar el registro. |
| CA-08 | DELETE existente devuelve 204 sin cuerpo. Un GET posterior y un segundo DELETE devuelven 404. |
| CA-09 | POST y PUT rechazan con 400 campos obligatorios ausentes o null, SKU inválido, nombre vacío y longitudes que exceden límites. |
| CA-10 | Precio 0.01 y 9999999999.99 son válidos; cero, negativos, exceso de rango y 1.001 son inválidos. Stock 0 y 2147483647 son válidos; negativos, fracciones y exceso de rango son inválidos. |
| CA-11 | JSON mal formado, cuerpo vacío, números enviados como strings, campos desconocidos o id enviado en el cuerpo devuelven 400 INVALID_REQUEST. |
| CA-12 | IDs cero, negativos, no numéricos o mayores que int64 devuelven 400; las infracciones de ID usan VALIDATION_ERROR. |
| CA-13 | Content-Type no admitido devuelve 415. Método no admitido devuelve 405 y Allow. Los errores previstos tienen el contrato uniforme indicado. |
| CA-14 | Error inesperado de persistencia produce 500 INTERNAL_ERROR sin filtrar detalles internos ni devolver éxito. |
| CA-15 | Un arranque nuevo inicializa el esquema sin intervención. Reiniciar conserva datos; recrear el contenedor con el mismo volumen también. |
| CA-16 | Dos creaciones concurrentes con el mismo SKU normalizado producen exactamente un 201 y un 409, con un solo producto persistido. |
| CA-17 | Una validación fallida o conflicto de PUT deja el producto original completo y sin modificaciones. |
| CA-18 | Revisar los caminos HTTP-negocio-persistencia confirma Mono/Flux, R2DBC y ausencia de bloqueos o suscripciones manuales. |
| CA-19 | Pruebas de servicios cubren éxito, ausencia, conflicto, propagación de errores y preservación de datos; WebTestClient cubre contratos, estados y validación. Todas pasan. |
| CA-20 | La verificación genera informe JaCoCo y falla si las líneas cubiertas de servicios son menores al 70 %. |
| CA-21 | Un entorno con Docker y Compose construye e inicia el servicio usando el comando del README; las cinco operaciones pueden consumirse con sus ejemplos. |
| CA-22 | La entrega contiene SDD, código sin comentarios/Javadoc, schema.sql, Dockerfile, docker-compose.yml y README completo. |

## 9. Condición de cierre de la fase 1

La fase se completa con el alcance y los supuestos explícitos, reglas y contratos definidos, criterios de aceptación identificados y todos los requisitos del PDF trazados. Esto no significa que las funcionalidades estén implementadas, probadas o aprobadas por el usuario de forma individual.

El diseño de fase 2 se encuentra en 02-diseno.md y sus decisiones en 03-decisiones.md: organización interna, responsabilidades, esquema, inicialización, traducción de errores, versiones y estrategia de pruebas. Las fases posteriores deberán cumplir esta especificación o registrar expresamente sus cambios. La compilación objetivo es Java 21 y el framework Spring Boot 3.5.16, con dependencias administradas por su BOM, resolución y arranque verificados desde fase 3.

CA-18 verifica las rutas de aplicación y su acceso por R2DBC. El límite interno de operaciones bloqueantes de H2, descrito por el propio driver, se documenta en 02-diseno.md §10 sin permitir bloqueos explícitos en la aplicación. El diseño también concreta que escala de precio superior a dos se rechaza, incluso con ceros finales; un stock fuera de int32 se clasifica como INVALID_REQUEST durante decodificación.
