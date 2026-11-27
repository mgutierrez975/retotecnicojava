package com.challenge.products.controller;

import com.challenge.products.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ActiveProfiles("test")
@AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductApiFailureTest {

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private ProductRepository repository;

    @Test
    void returnsSanitized500ForReadFailureBeforeWritingAList() {
        when(repository.findAllByEstadoTrueOrderByIdAsc())
                .thenReturn(Flux.error(new IllegalStateException("SQL private_table C:/private/password")));

        client.get().uri("/api/v1/products").exchange().expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.status").isEqualTo(500)
                .jsonPath("$.code").isEqualTo("INTERNAL_ERROR")
                .jsonPath("$.violations").isEmpty()
                .jsonPath("$.message").isEqualTo("Ocurrió un error interno")
                .consumeWith(result -> assertThat(new String(result.getResponseBody(),
                        java.nio.charset.StandardCharsets.UTF_8)).doesNotContain("private_table", "password", "SQL"));
    }

    @Test
    void doesNotMisclassifyAnUnrecognizedIntegrityErrorAsSkuConflict() {
        when(repository.save(any())).thenReturn(Mono.error(new DataIntegrityViolationException("private detail")));

        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"sku":"TEC-001","name":"Teclado","price":1.00,"stock":0}
                        """)
                .exchange().expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.code").isEqualTo("INTERNAL_ERROR");
    }
}
