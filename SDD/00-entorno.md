# Fase 0: preparación y verificación del entorno

Estado: COMPLETADA.
Fecha: 26 de noviembre de 2026, America/Lima.
Directorio del proyecto: C:/Users/mario/Projects/backend-reactive-challenge.

## Configuración realizada

- JAVA_HOME de usuario: C:/Users/mario/.jdks/openjdk-24.0.2+12-54.
- MAVEN_HOME de usuario: C:/Users/mario/AppData/Local/Programs/IntelliJ IDEA Community Edition 2025.2.1/plugins/maven/lib/maven3.
- Se añadieron sus directorios bin al PATH de usuario sin quitar las entradas existentes.
- Respaldo previo de variables: C:/Users/mario/.codex/environment-backups/phase0-20261126-180312.json.
- Docker Desktop está iniciado con contexto desktop-linux y motor Linux.
- No se instalaron JDK ni Maven adicionales. Maven depende de la instalación actual de IntelliJ; el Wrapper del proyecto se añadirá en fase 3.
- Las terminales y aplicaciones abiertas antes de este cambio pueden requerir reiniciarse para heredar las variables nuevas.

## Herramientas comprobadas

| Herramienta | Versión o estado |
|---|---|
| java y javac | OpenJDK 24.0.2 |
| Maven | 3.9.9 |
| Git | 2.56.0.windows.4, disponible desde el entorno Codex |
| Docker Engine y cliente | 29.8.1 |
| Docker Desktop | 4.93.0 |
| Docker Compose | 5.5.1 |
| WSL | Versión predeterminada 2, distribución predeterminada Ubuntu |
| Editores | IntelliJ IDEA Community 2025.2.1 y VS Code detectados |

## Evidencia funcional

La prueba aislada se encuentra en C:/tmp/backend-reactive-phase0. No implementa funcionalidades del reto.

- Maven Central: HTTP 200 y dependencias descargadas correctamente.
- mvn -U -B -ntp verify: BUILD SUCCESS, salida 0.
- Compilación con JDK 24 y release 21, incluido un Record.
- Spring Boot 3.5.7 empleado únicamente en la prueba de entorno; la versión definitiva se fijará al crear el proyecto.
- JUnit 5: 3 pruebas ejecutadas, 0 fallos, 0 errores y 0 omitidas.
- Consulta SELECT 1 a H2 mediante R2DBC y verificación reactiva con StepVerifier.
- Ruta WebFlux verificada mediante WebTestClient.
- Mock creado y verificado mediante Mockito.
- Agente JaCoCo 0.8.14 cargado durante la ejecución de pruebas. El umbral de cobertura del servicio queda para la fase 6.
- docker run --rm hello-world: ejecución correcta, salida 0.
- docker compose up --abort-on-container-exit --exit-code-from environment-check: ejecución correcta, salida 0.
- Contenedor y red de la prueba Compose retirados con docker compose down.
- El microservicio y su imagen Docker todavía no existen; se implementarán y comprobarán en sus fases correspondientes.

Los mensajes de acceso nativo de Maven y carga dinámica de Mockito con JDK 24 no impidieron compilar ni ejecutar las pruebas. Al configurar el proyecto se definirá explícitamente la configuración de agentes de pruebas.

## Archivos de evidencia

- evidencias/fase0/maven-verify.log
- evidencias/fase0/tests.txt

## Referencia técnica

Compatibilidad Java y Maven de Spring Boot 3.5: https://docs.spring.io/spring-boot/3.5/system-requirements.html

## Pendientes fuera de fase 0

Definir dominio, reglas y contratos en fase 1. Implementar el servicio, Maven Wrapper, cobertura de negocio e imagen Docker en fases posteriores. El entorno queda disponible para comenzar.
