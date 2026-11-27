# Convenciones del proyecto

- SDD es una carpeta versionada de documentación, sin herramientas adicionales obligatorias.
- El PDF original se conserva en esta carpeta como fuente de requisitos.
- El código del proyecto no llevará comentarios ni Javadoc. Las decisiones y explicaciones se documentan en SDD y README.
- Usar nombres descriptivos en clases, métodos, variables y pruebas.
- El dominio de trabajo, las reglas y los contratos se definen en 01-especificacion.md; las decisiones adicionales al PDF están identificadas y son revisables.
- No se ha implementado el microservicio en la fase 0.
- La prueba de entorno está aislada en C:/tmp/backend-reactive-phase0 y no es la base del proyecto.
- Arquitectura vigente por acuerdo del usuario: Controller → Service → ReactiveCrudRepository, sin ProductStore ni adaptador adicional.
- Maven Wrapper usa lanzadores mínimos propios sin comentarios y un JAR oficial sin modificar. Sus textos legales se conservan en archivos LICENSE y NOTICE separados del código.
