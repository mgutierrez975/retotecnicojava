FROM eclipse-temurin:21.0.13.1_2-jdk-jammy@sha256:b2711c65970c1227197c29c46e669bfdbb137524e9da0e664703a140ec25a040 AS build

WORKDIR /workspace

COPY .mvn .mvn
COPY pom.xml mvnw ./
COPY src src

RUN --mount=type=cache,target=/root/.m2 sh ./mvnw -B -ntp clean verify

FROM eclipse-temurin:21.0.13.1_2-jre-jammy@sha256:a8bff88f760e87e0c8844f8461f807c203fd5e8f78c951c843024647e965eaf5 AS runtime

WORKDIR /app

RUN groupadd --gid 10001 app \
    && useradd --uid 10001 --gid 10001 --no-create-home --home-dir /app --shell /usr/sbin/nologin app \
    && mkdir -p /app/data \
    && chown 10001:10001 /app/data

COPY --from=build /workspace/target/products-service-0.0.1-SNAPSHOT.jar /app/products-service.jar

USER 10001:10001

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=5s --start-period=20s --retries=5 CMD ["curl", "--fail", "--silent", "--show-error", "--max-time", "3", "--output", "/dev/null", "http://localhost:8080/api/v1/products"]

ENTRYPOINT ["java", "-jar", "/app/products-service.jar"]
