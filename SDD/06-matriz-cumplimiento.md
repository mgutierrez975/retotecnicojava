# Matriz de requisitos y cumplimiento

Estado final: todos los requisitos de entrega implementados y verificados dentro del alcance especificado; fases 0 a 8 completadas. Las evidencias de fases anteriores mantienen su contexto histórico.

| ID | Origen | Requisito | Especificación | Criterios | Fases de ejecución | Estado |
|---|---|---|---|---|---|---|
| PDF-01 | PDF §1 | Microservicio con dominio acotado y reactividad de extremo a extremo | §2, RT-02 a RT-06 | CA-01 a CA-08, CA-18 | 2–5 | Implementado y verificado, con límite interno de H2 documentado |
| PDF-02 | PDF §2 | Java 17+, Records y APIs funcionales | RT-01, RT-06 | CA-18, CA-22 | 3, 5, 8 | Implementado y revisado en entrega |
| PDF-03 | PDF §2 | Spring Boot 3.x y WebFlux | RT-02 | CA-18, CA-21 | 3, 5 | Implementado y verificado |
| PDF-04 | PDF §2 y §3.B | Spring Data R2DBC y H2 con driver R2DBC | RT-03 | CA-15, CA-18 | 3, 4 | Implementado y verificado, incluido HTTP |
| PDF-05 | PDF §3.A | CRUD de al menos cuatro endpoints con Mono y Flux | §5, RT-02 | CA-01 a CA-08 | 5 | Cinco operaciones implementadas y verificadas |
| PDF-06 | PDF §3.A | Manejo de errores reactivo estandarizado | §6, RT-07 | CA-09 a CA-14 | 5, 6 | Implementado; integración verificada |
| PDF-07 | PDF §3.A | Lambdas, Streams y Optional donde apliquen | RT-06 | CA-18, CA-22 | 5, 8 | Implementado en normalización, validación y composición |
| PDF-08 | PDF §3.B | schema.sql e inicialización automática | RT-04 | CA-15 | 4, 6 | Implementado y verificado |
| PDF-09 | PDF §2 y §3.C | JUnit 5, Mockito, servicios y WebTestClient | RT-08 | CA-19 | 6 | Implementado y verificado: 124 pruebas |
| PDF-10 | PDF §3.C | JaCoCo y mínimo 70 % en servicios | RT-09 | CA-20 | 6 | Implementado y verificado: 100 % de líneas, mínimo obligatorio 70 % |
| PDF-11 | PDF §3.D | Imagen construible con Dockerfile | RT-10 | CA-21, CA-22 | 7 | Implementado y verificado desde fuentes en Java 21/Linux |
| PDF-12 | PDF §3.D | docker-compose.yml y arranque con un comando | RT-10 | CA-21 | 7 | Implementado y verificado, servicio healthy |
| PDF-13 | PDF §4.1 | Repositorio limpio y principios SOLID | RT-11 | CA-22 | 2–8 | Revisado; Git local y exclusiones de entrega preparados |
| PDF-14 | PDF §4.2 | README de compilación y ejecución Docker | RT-12 | CA-21, CA-22 | 8 | Documentado y verificado |
| PDF-15 | PDF §4.2 | README de tests y reporte de cobertura | RT-12 | CA-20, CA-22 | 8 | Documentado y verificado |
| PDF-16 | PDF §4.2 | Ejemplos cURL o colección Postman | RT-12 | CA-21, CA-22 | 8 | Ejemplos cURL y JSON ejecutados y verificados |
| USR-01 | Usuario | SDD como carpeta con información adicional y PDF | §1, RT-11 | CA-22 | 0–8 | Carpeta y PDF presentes; documentación evolutiva |
| USR-02 | Usuario | Código sin comentarios ni Javadoc | RT-11, convenciones.md | CA-22 | 3–8 | Fuentes, pruebas y scripts propios revisados |
| DEC-01 | Decisión de especificación | Productos, campos y cinco rutas | §2 a §5 | CA-01 a CA-12 | 4–6 | Implementado y verificado |
| DEC-02 | Decisión de especificación | SKU único normalizado y errores HTTP | RN-02, §6 | CA-03, CA-07, CA-13, CA-16 | 4–6 | Implementado y verificado |
| DEC-03 | Decisión de especificación | H2 en archivo y volumen persistente | RN-08, RT-03 | CA-15 | 4, 7 | Archivo, reinicio y recreación con volumen verificados |

Las referencias de secciones, RT y CA corresponden a 01-especificacion.md. La validación del entorno de fase 0 no constituye evidencia de implementación para esta matriz.

## Trazabilidad del diseño de fase 2

| Requisitos | Secciones de 02-diseno.md | Decisiones |
|---|---|---|
| PDF-01, PDF-05, PDF-07, PDF-13 | §1 a §3: arquitectura, contratos y validación | ADR-01, ADR-02, ADR-08, ADR-09, ADR-12 |
| PDF-02, PDF-03 | §8: versiones y construcción | ADR-03, ADR-04 |
| PDF-04, PDF-08, DEC-03 | §4, §5, §7, §10: esquema, atomicidad, inicialización y límite H2 | ADR-05 a ADR-08 |
| PDF-06, DEC-02 | §3, §5, §6: validación, SKU y errores | ADR-07, ADR-09 a ADR-11 |
| PDF-09, PDF-10 | §9: pruebas y cobertura | ADR-13 |
| PDF-11, PDF-12 | §7, §8: despliegue previsto y construcción | ADR-03, ADR-05 |
| PDF-14, PDF-15, PDF-16 | §7 a §9: comandos y verificaciones que documentará el README | ADR-04, ADR-13 |
| USR-01, USR-02 | Documentos de SDD, §1 y §8; convenciones.md | ADR-14 |
| DEC-01 | §2 a §4: operaciones, valores y almacenamiento | ADR-02, ADR-08 a ADR-10 |

Los apartados siguientes son históricos y describen el estado observado en cada fase. El estado vigente se muestra en la tabla inicial y en el cierre de fase 8. Diseñar una restricción o prueba no equivale a ejecutarla; las afirmaciones de verificación tienen evidencia asociada.

## Evidencia parcial de fase 3

- PDF-02: compilación release 21 comprobada. Records y programación funcional de negocio pendientes.
- PDF-03: Boot 3.5.16 y servidor reactivo Netty iniciados en pruebas y desde JAR.
- PDF-04: dependencias Spring Data R2DBC/H2 resueltas y SELECT 1 mediante R2DBC correcto. Modelo, schema.sql y almacenamiento en archivo pendientes de fase 4.
- PDF-09: JUnit 5 y WebTestClient ejecutados para dos verificaciones de infraestructura; Mockito resuelto y agente configurado. Pruebas de servicios/controladores de negocio pendientes.
- PDF-10: agente e informe JaCoCo operativos. Sin clases de servicio todavía; no se acredita el mínimo del 70 %.
- USR-02: fuentes, configuración y lanzadores propios revisados sin comentarios explicativos ni Javadoc.
- Arquitectura simplificada conforme al acuerdo del usuario: dependencias directas Controller → Service → ReactiveCrudRepository. Las referencias a ProductStore en decisiones describen únicamente la propuesta sustituida.

Evidencia: 05-verificacion.md y evidencias/fase3. Ninguna prueba de fase 3 acredita el CRUD o la persistencia del catálogo.

## Evidencia de fase 4

- PDF-04 y PDF-08: modelo Product, repositorio ReactiveCrudRepository, esquema obligatorio y acceso exclusivamente por R2DBC. Configuración predeterminada de H2 en archivo comprobada desde el JAR.
- CA-15 y RN-08, parte local: crear tabla al iniciar, cerrar contexto, reabrir mismo archivo y conservar registros e identificadores; esquema idempotente. Recreación de contenedor con volumen pendiente de fase 7.
- CA-03, CA-07, CA-08, CA-16 y CA-17, parte de almacenamiento: restricción de SKU, dos inserciones concurrentes, contador de UPDATE/DELETE y conservación de datos ante conflicto comprobados. Estados HTTP y SKU normalizado dependen de fase 5/6.
- Límites numéricos, campos obligatorios y tamaños verificados en la tabla. Validación de entrada, escala decimal y normalización no pertenecen al repositorio y se implementarán en fase 5.
- 25 pruebas ejecutadas: 21 de repositorio, 2 de archivo/inicialización y 2 de arranque/R2DBC; sin fallos ni errores.
- El caso de esquema ausente falla al iniciar de forma intencional y su excepción está verificada por una prueba correcta.

Evidencia: 05-verificacion.md y evidencias/fase4. Persistencia verificada no implica cumplimiento del CRUD HTTP ni del 70 % de cobertura de servicios.

## Evidencia de fase 5

- CA-01 a CA-08: ciclo CRUD, Location, orden, consulta, reemplazo completo, conservación de ID, ausencia sin upsert y eliminación verificados con WebTestClient/H2 y desde el JAR.
- CA-09 a CA-13: campos inválidos, límites, escala, JSON mal formado, propiedades desconocidas, coerciones, IDs, 405/Allow y 415 verificados. Infracciones se validan antes de consultar el ID.
- CA-14: fallo de lectura y error de integridad desconocido simulados con Mockito sobre ProductRepository; 500 sanitizado, sin detalles internos en el cuerpo.
- CA-16: dos solicitudes WebClient al servidor real con SKU equivalente producen 201 y 409; queda un registro.
- CA-17: entrada inválida o conflicto en PUT conserva todos los campos originales.
- CA-18: Mono/Flux, Records, Optional y Streams presentes; revisión de fuentes sin bloqueos o suscripciones manuales y sin acceso JDBC explícito.
- CA-19: pruebas integradas disponibles, incluidas fallas simuladas; pruebas unitarias específicas de servicios/controladores pendientes de fase 6.
- CA-20: informe JaCoCo generado, pero gate de cobertura pendiente de fase 6. No se declara cumplido todavía.

Evidencia: 77 pruebas correctas y CRUD desde el JAR registrados en 05-verificacion.md y evidencias/fase5. Fases 7 y 8 pendientes para contenedores y entrega.

## Evidencia de fase 6

- PDF-09 / CA-19: 23 casos de ProductServiceTest con JUnit 5, Mockito y StepVerifier; 4 casos de ProductValidatorTest; 20 casos de ProductControllerTest con WebFluxTest y WebTestClient, sin base de datos en el slice. Se conservan las 77 pruebas anteriores.
- Se verifica ausencia de llamadas al repositorio para entradas inválidas, propagación de errores, clasificación precisa del conflicto y desaparición de una fila entre lectura y actualización. El controlador comprueba contratos, Clock UTC determinista, errores anteriores al handler y evita un 200 parcial si el listado falla después de emitir un producto.
- PDF-10 / CA-20: clean verify correcto con JaCoCo y regla LINE/COVEREDRATIO >= 0.70 en servicios. Medición: 48 cubiertas, 0 omitidas, 100 % en ProductService y ProductValidator agregados.
- La prueba negativa con solo el slice de controlador y datos nuevos obtiene 0 % de servicios y provoca BUILD FAILURE por el umbral real de 70 %. No se elevó el umbral artificialmente ni se redujo la regla para la ejecución correcta.
- Maven Enforcer rechaza datos JaCoCo ausentes; el check añade LINE/TOTALCOUNT >= 1 y no admite un conjunto de análisis vacío.
- Evidencia: evidencias/fase6/maven-verify.log, tests.txt, jacoco.xml, coverage-summary.json y los logs/resultados de coverage-negative y coverage-missing. Informe HTML local en target/site/jacoco/index.html.

CA-21 y la parte Docker de CA-15 siguen pendientes de fase 7. README final, ejemplos y revisión total corresponden a fase 8.

## Evidencia de fase 7

- PDF-11 y PDF-12: Dockerfile y docker-compose.yml construyen e inician con docker compose up --build --detach --wait. Motor Linux, código fuente completo y sin depender del JDK/Maven del host.
- CA-15 / RN-08: el contenedor se detuvo con cierre graceful, fue recreado con ID distinto y conservó el mismo volumen y producto. El producto de prueba se eliminó al terminar; no se borró el volumen.
- CA-19 y CA-20: el build Docker ejecutó las mismas 124 pruebas con Java 21/Linux y la regla JaCoCo. Reporte Linux: 48/48 líneas en servicios, mínimo 70 %.
- CA-21, parte de despliegue: servicio healthy y cinco operaciones comprobadas sobre el contenedor. También se verificaron respuestas 400 y 409. Los ejemplos cURL finales del README quedan para fase 8.
- Runtime comprobado con UID 10001, sin javac, mvn o fuentes; imágenes base fijadas por digest.
- Evidencia: compose-up-build.log, compose-verification.json, image-runtime.json, jacoco-linux.xml y linux-tests.txt en evidencias/fase7. Comandos y alcance detallados en 05-verificacion.md.

PDF-14 a PDF-16 y CA-22 se revisarán de forma integral en fase 8; las instrucciones básicas de Docker y pruebas ya están en README.

## Evidencia final de fase 8

- Relectura del PDF y contraste de sus 16 requisitos con código, configuración, pruebas y README. Requisitos adicionales del usuario y decisiones del proyecto separados.
- README contiene instrucciones Docker, compilación local, tests, informe JaCoCo, límites de alcance y cinco operaciones cURL con archivos JSON entregados.
- cURL ejecutado en una instancia temporal: 201/200/200/200/204 y casos 400/409/404 correctos. Caracteres UTF-8 conservados. URL e ID se tomaron de la instancia/respuesta, sin depender del servicio original.
- CA-21 completado: arranque Compose y ejemplos consumibles verificados. CA-22 completado: fuente, SDD/PDF, esquema, Docker, Compose y README presentes.
- Revisión de responsabilidades e inyección por constructor, encapsulación SQL en repositorio, tipos reactivos y ausencia de bloqueos/JDBC explícitos. No se encontraron cambios de aplicación necesarios para cerrar la entrega.
- Repositorio local y paquete de fuentes excluyen datos, target, archivos de entorno e IDE. Wrapper y sus archivos legales incluidos. Código propio sin comentarios ni Javadoc.
- Evidencia en evidencias/fase8 y resultado de entrega en 07-entrega.md. Las 124 pruebas y el 100 % de líneas de servicios de fases 6/7 siguen correspondiendo al código entregado.

No quedan fases de implementación pendientes. La limitación interna del motor H2 se conserva documentada; no se atribuye una garantía absoluta de no bloqueo al driver.
