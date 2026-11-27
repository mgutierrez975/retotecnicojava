package com.challenge.products;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.reactive.context.ReactiveWebServerApplicationContext;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductsApplicationTest {

    @Autowired
    private ReactiveWebServerApplicationContext context;

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private DatabaseClient databaseClient;

    @Test
    void startsReactiveHttpServer() {
        assertThat(context.getWebServer().getPort()).isPositive();

        webTestClient.get()
                .uri("/api/v1/products")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$").isArray();
    }

    @Test
    void connectsToH2UsingR2dbc() {
        var result = databaseClient.sql("SELECT 1 AS result")
                .map((row, metadata) -> row.get("result", Integer.class))
                .one();

        StepVerifier.create(result)
                .expectNext(1)
                .expectComplete()
                .verify(Duration.ofSeconds(10));
    }
}
