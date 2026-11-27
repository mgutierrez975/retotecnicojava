# Plan de implementación

| Fase | Alcance | Estado |
|---|---|---|
| 0 | Preparar y verificar Java, Maven, Docker y Compose | Completada |
| 1 | Especificar dominio, reglas, contratos y criterios de aceptación | Completada |
| 2 | Diseñar arquitectura, modelo y errores | Completada |
| 3 | Crear proyecto Spring Boot y Maven Wrapper | Completada |
| 4 | Implementar H2, R2DBC y schema.sql | Completada |
| 5 | Implementar CRUD reactivo, validaciones y errores | Completada |
| 6 | Pruebas y JaCoCo con cobertura mínima del 70 % en servicios | Completada |
| 7 | Dockerfile y docker-compose.yml del microservicio | Completada |
| 8 | README, ejemplos cURL y revisión de cumplimiento | Completada |

Los estados describen trabajo del proyecto; las pruebas aisladas de fase 0 no completan las fases de implementación.

Estado vigente: todas las fases completadas. Los párrafos siguientes conservan los resultados históricos de cada fase; las menciones de pendientes en ellos corresponden a ese momento del desarrollo.

Fase 1: especificación, contrato OpenAPI y matriz de requisitos preparados. Se adopta productos como dominio de trabajo; las decisiones adicionales al PDF se explicitan en 01-especificacion.md. El contrato de negocio sigue pendiente de implementación.

Fase 2: arquitectura, contratos internos, DDL diseñado, concurrencia, errores, configuración, versiones y estrategia de pruebas documentados en 02-diseno.md y 03-decisiones.md. El diseño conserva el contrato de cinco operaciones; sus detalles ejecutables se validarán durante las fases 3 a 7. Evidencia de revisión documental: evidencias/fase2/revision-diseno.txt.

Antes de fase 3 el usuario aceptó simplificar a Controller → Service → ReactiveCrudRepository. Se actualizaron diseño y decisiones; no se implementarán puertos ni adaptadores adicionales.

Fase 3: proyecto base Spring Boot 3.5.16, compilación release 21, Maven Wrapper 3.3.4 con Maven 3.9.9, dependencias WebFlux/R2DBC/validación/tests y JaCoCo inicial. clean verify correcto, dos pruebas de infraestructura aprobadas, JAR ejecutable comprobado y árbol de dependencias registrado. Detalles y límites en 05-verificacion.md. H2 usa memoria temporalmente; persistencia de productos, CRUD y umbral de cobertura siguen pendientes.

Fase 4: Product inmutable, ProductRepository reactivo, schema.sql idempotente y H2 en archivo implementados. La configuración predeterminada reemplaza la memoria temporal de fase 3 por data/products.mv.db. verify correcto con 25 pruebas; incluye concurrencia de SKU, mutaciones atómicas, restricciones, reinicio e inicialización obligatoria. JAR con configuración predeterminada comprobado. CRUD HTTP y validación de negocio siguen pendientes de fase 5; cobertura de servicios y despliegue quedan para fases 6 y 7.

Fase 5: cinco endpoints, servicio reactivo, normalización, validación, JSON estricto y errores uniformes implementados. verify correcto con 77 pruebas. Se comprobó el CRUD desde el JAR usando H2 en archivo temporal y dos solicitudes HTTP concurrentes con SKU equivalente. Código propio sin comentarios/Javadoc ni bloqueos explícitos. Fase 6 pendiente para pruebas unitarias de servicios/controladores y gate de cobertura; fases 7 y 8 pendientes.

Fase 6: pruebas unitarias de ProductService y ProductValidator, slice WebFluxTest de ProductController y verificación obligatoria de cobertura completados. clean verify correcto con 124 pruebas. Servicios: 48/48 líneas (100 %), frente a mínimo 70 %. JaCoCo rechaza cobertura insuficiente y Maven Enforcer rechaza datos ausentes, demostrados con archivos aislados sin modificar los resultados correctos. Fases 7 y 8 pendientes.

Fase 7: Dockerfile multietapa con imágenes Java 21 fijadas por digest, Compose, volumen H2 y healthcheck implementados. Un solo comando construye desde fuentes, ejecuta 124 pruebas y cobertura y deja el servicio healthy. CRUD, errores, UID no root y conservación de datos al recrear el contenedor verificados. Reportes de Linux extraídos de la etapa de build usando caché. Servicio disponible en localhost:8080; datos de prueba eliminados. Solo fase 8 pendiente.

Fase 8: README y ejemplos JSON/cURL completados y ejecutados, revisión integral de requisitos y fuentes realizada, documentación de entrega preparada y repositorio local listo. Se conserva la evidencia de 124 pruebas y 100 % de líneas de servicios del mismo código verificado en fases 6/7. Código y SDD se empaquetan desde Git, sin datos o compilados. No quedan fases pendientes.
