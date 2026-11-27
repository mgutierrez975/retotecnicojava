package com.challenge.products.repository;

import com.challenge.products.ProductsApplication;
import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.service.ProductService;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductFilePersistenceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @TempDir
    Path directory;

    @Test
    void preservesProductsAcrossRestartsAndReinitializesSchemaWithoutLosingData() {
        var databasePath = directory.resolve("nested #data/catalog").toAbsolutePath().toUri().getRawPath();
        var database = databasePath.replaceFirst("^/(?=[A-Za-z]:/)", "");
        var url = "r2dbc:h2:file:///" + database;
        var savedId = new AtomicLong();

        try (var context = start("--spring.r2dbc.url=" + url)) {
            var repository = context.getBean(ProductRepository.class);
            var product = new Product(null, "FILE-001", "Persistente", null, new BigDecimal("19.99"), 7);

            StepVerifier.create(repository.save(product))
                    .assertNext(saved -> savedId.set(saved.getId()))
                    .expectComplete().verify(TIMEOUT);
        }

        assertThat(directory.resolve("nested #data/catalog.mv.db")).exists();

        try (var context = start("--spring.r2dbc.url=" + url)) {
            var repository = context.getBean(ProductRepository.class);

            StepVerifier.create(repository.findById(savedId.get()))
                    .assertNext(saved -> {
                        assertThat(saved.getSku()).isEqualTo("FILE-001");
                        assertThat(saved.getName()).isEqualTo("Persistente");
                        assertThat(saved.getDescription()).isNull();
                        assertThat(saved.getPrice()).isEqualByComparingTo("19.99");
                        assertThat(saved.getStock()).isEqualTo(7);
                    })
                    .expectComplete().verify(TIMEOUT);

            StepVerifier.create(repository.save(new Product(null, "FILE-002", "Segundo", null,
                            BigDecimal.ONE, 0)))
                    .assertNext(saved -> assertThat(saved.getId()).isGreaterThan(savedId.get()))
                    .expectComplete().verify(TIMEOUT);
            StepVerifier.create(repository.count()).expectNext(2L).expectComplete().verify(TIMEOUT);
        }
    }

    @Test
    void upgradesThePreviousSchemaAndPreservesInactiveStateAcrossRestarts() {
        var databasePath = directory.resolve("legacy/catalog").toAbsolutePath().toUri().getRawPath();
        var url = "r2dbc:h2:file:///" + databasePath.replaceFirst("^/(?=[A-Za-z]:/)", "");
        var savedId = new AtomicLong();

        try (var context = start("--spring.r2dbc.url=" + url,
                "--spring.sql.init.schema-locations=classpath:schema-before-estado.sql")) {
            var client = context.getBean(DatabaseClient.class);
            StepVerifier.create(client.sql("""
                    INSERT INTO products (sku, name, description, price, stock)
                    VALUES ('LEGACY-001', 'Existente', 'Conservar', 19.99, 7)
                    """).fetch().rowsUpdated()).expectNext(1L).expectComplete().verify(TIMEOUT);
            StepVerifier.create(client.sql("SELECT id FROM products WHERE sku = 'LEGACY-001'")
                    .map((row, metadata) -> row.get("id", Long.class)).one())
                    .assertNext(savedId::set).expectComplete().verify(TIMEOUT);
        }

        try (var context = start("--spring.r2dbc.url=" + url)) {
            var repository = context.getBean(ProductRepository.class);
            StepVerifier.create(repository.findByIdAndEstadoTrue(savedId.get())).assertNext(saved -> {
                assertThat(saved.isEstado()).isTrue();
                assertThat(saved.getVersion()).isZero();
                assertThat(saved.getDescription()).isEqualTo("Conservar");
            }).expectComplete().verify(TIMEOUT);
            StepVerifier.create(context.getBean(ProductService.class).replace(savedId.get(),
                            new ProductDraft("LEGACY-001", "Existente", "Conservar", new BigDecimal("19.99"), 7, false)))
                    .assertNext(saved -> assertThat(saved.isEstado()).isFalse())
                    .expectComplete().verify(TIMEOUT);
        }

        try (var context = start("--spring.r2dbc.url=" + url)) {
            var repository = context.getBean(ProductRepository.class);
            StepVerifier.create(repository.findById(savedId.get())).assertNext(saved -> {
                assertThat(saved.isEstado()).isFalse();
                assertThat(saved.getSku()).isEqualTo("LEGACY-001");
                assertThat(saved.getPrice()).isEqualByComparingTo("19.99");
                assertThat(saved.getStock()).isEqualTo(7);
            }).expectComplete().verify(TIMEOUT);
            StepVerifier.create(repository.findByIdAndEstadoTrue(savedId.get())).expectComplete().verify(TIMEOUT);
            StepVerifier.create(repository.findAllByEstadoTrueOrderByIdAsc()).expectComplete().verify(TIMEOUT);
            StepVerifier.create(repository.count()).expectNext(1L).expectComplete().verify(TIMEOUT);
        }
    }

    @Test
    void failsStartupWhenTheRequiredSchemaIsMissing() {
        assertThatThrownBy(() -> start(
                "--spring.r2dbc.url=r2dbc:h2:mem:///missing-" + UUID.randomUUID(),
                "--spring.sql.init.schema-locations=classpath:missing-schema.sql"))
                .hasStackTraceContaining("missing-schema.sql");
    }

    private ConfigurableApplicationContext start(String... arguments) {
        var options = new String[arguments.length + 3];
        options[0] = "--spring.main.web-application-type=none";
        options[1] = "--spring.main.banner-mode=off";
        options[2] = "--logging.level.root=ERROR";
        System.arraycopy(arguments, 0, options, 3, arguments.length);
        return new SpringApplicationBuilder(ProductsApplication.class).run(options);
    }
}
