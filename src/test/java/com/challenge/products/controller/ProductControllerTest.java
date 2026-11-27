package com.challenge.products.controller;

import com.challenge.products.config.JsonConfiguration;
import com.challenge.products.dto.ProductResponse;
import com.challenge.products.exception.ApiErrorFactory;
import com.challenge.products.exception.DuplicateSkuException;
import com.challenge.products.exception.ProductNotFoundException;
import com.challenge.products.exception.ProductValidationException;
import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.model.ValidationIssue;
import com.challenge.products.service.ProductService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@WebFluxTest(ProductController.class)
@Import({ApiErrorFactory.class, JsonConfiguration.class, ProductControllerTest.FixedClockConfiguration.class})
class ProductControllerTest {

    private static final String BASE = "/api/v1/products";
    private static final String BODY = """
            {"sku":" tec-001 ","name":" Teclado ","price":1.00,"stock":0}
            """;

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private ProductService service;

    @Test
    void createsWithLocationAndPassesANormalizedDraft() {
        when(service.create(any())).thenReturn(Mono.just(product()));

        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(BODY)
                .exchange().expectStatus().isCreated().expectHeader().valueEquals(HttpHeaders.LOCATION, BASE + "/42")
                .expectBody().jsonPath("$.id").isEqualTo(42)
                .jsonPath("$.sku").isEqualTo("TEC-001")
                .jsonPath("$.description").isEmpty();

        var draft = ArgumentCaptor.forClass(ProductDraft.class);
        verify(service).create(draft.capture());
        assertThat(draft.getValue().sku()).isEqualTo("TEC-001");
        assertThat(draft.getValue().name()).isEqualTo("Teclado");
        assertThat(draft.getValue().description()).isNull();
        assertThat(draft.getValue().price()).isEqualByComparingTo("1.00");
        assertThat(draft.getValue().stock()).isZero();
    }

    @Test
    void returnsAnArrayForAnEmptyOrPopulatedFlux() {
        when(service.findAll()).thenReturn(Flux.empty(), Flux.just(product()));

        client.get().uri(BASE).exchange().expectStatus().isOk().expectBody().json("[]");
        client.get().uri(BASE).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$[0].id").isEqualTo(42)
                .jsonPath("$.length()").isEqualTo(1);
    }

    @Test
    void mapsAnIndividualProductToThePublicResponse() {
        when(service.findById(42L)).thenReturn(Mono.just(product()));

        client.get().uri(BASE + "/42").exchange().expectStatus().isOk()
                .expectBody(ProductResponse.class)
                .isEqualTo(new ProductResponse(42L, "TEC-001", "Teclado", null, new BigDecimal("1.00"), 0, true));
        verify(service).findById(42L);
    }

    @Test
    void replacesAllFieldsAndPassesThePathIdToTheService() {
        when(service.replace(eq(42L), any())).thenReturn(Mono.just(product()));

        client.put().uri(BASE + "/42").contentType(MediaType.APPLICATION_JSON).bodyValue(BODY)
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(42);

        var draft = ArgumentCaptor.forClass(ProductDraft.class);
        verify(service).replace(eq(42L), draft.capture());
        assertThat(draft.getValue().sku()).isEqualTo("TEC-001");
        assertThat(draft.getValue().description()).isNull();
    }

    @Test
    void deactivatesByIdWithoutARequestBodyAndReturns204() {
        when(service.deactivate(42L)).thenReturn(Mono.empty());

        client.delete().uri(BASE + "/42").exchange().expectStatus().isNoContent().expectBody().isEmpty();

        verify(service).deactivate(42L);
    }

    @ParameterizedTest
    @MethodSource("deactivationErrors")
    void returnsAnErrorWhenDeactivationFails(Throwable error, int status, String code) {
        when(service.deactivate(42L)).thenReturn(Mono.error(error));

        client.delete().uri(BASE + "/42").exchange().expectStatus().isEqualTo(status)
                .expectBody().jsonPath("$.code").isEqualTo(code);
    }

    static Stream<Arguments> deactivationErrors() {
        return Stream.of(
                Arguments.of(new ProductNotFoundException(), 404, "PRODUCT_NOT_FOUND"),
                Arguments.of(new OptimisticLockingFailureException("stale product"), 409, "PRODUCT_CONFLICT"),
                Arguments.of(new IllegalStateException("storage failure"), 500, "INTERNAL_ERROR"));
    }

    @Test
    void passesFalseStateToReplacementAndReturnsIt() {
        when(service.replace(eq(42L), any())).thenReturn(Mono.just(product().withDraft(
                new ProductDraft("TEC-001", "Teclado", null, new BigDecimal("1.00"), 0, false))));

        client.put().uri(BASE + "/42").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"sku\":\"TEC-001\",\"name\":\"Teclado\",\"price\":1.00,\"stock\":0,\"estado\":false}")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.estado").isEqualTo(false);
        var draft = ArgumentCaptor.forClass(ProductDraft.class);
        verify(service).replace(eq(42L), draft.capture());
        assertThat(draft.getValue().estado()).isFalse();
    }

    @ParameterizedTest
    @MethodSource("businessErrors")
    void translatesServiceFailuresWithDeterministicUtcTimestamp(Throwable error, int status, String code) {
        when(service.findById(42L)).thenReturn(Mono.error(error));

        client.get().uri(BASE + "/42?private=value").exchange().expectStatus().isEqualTo(status)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody().jsonPath("$.timestamp").isEqualTo("2026-11-26T12:00:00Z")
                .jsonPath("$.status").isEqualTo(status)
                .jsonPath("$.code").isEqualTo(code)
                .jsonPath("$.path").isEqualTo(BASE + "/42")
                .jsonPath("$.message").isNotEmpty();
    }

    @Test
    void returns500RatherThanAPartial200WhenAListFailsAfterAnItem() {
        when(service.findAll()).thenReturn(Flux.just(product())
                .concatWith(Mono.error(new IllegalStateException("private storage detail"))));

        client.get().uri(BASE).exchange().expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.code").isEqualTo("INTERNAL_ERROR")
                .jsonPath("$.message").isEqualTo("Ocurrió un error interno")
                .jsonPath("$.violations").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", "9223372036854775808"})
    void rejectsInvalidIdsWithoutInvokingTheService(String id) {
        client.get().uri(BASE + "/" + id).exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.violations[0].field").isEqualTo("id");
        client.put().uri(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON).bodyValue(BODY)
                .exchange().expectStatus().isBadRequest();
        client.delete().uri(BASE + "/" + id).exchange().expectStatus().isBadRequest();
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "{\"id\":1}", "{\"price\":\"1.00\"}", "{\"stock\":1.5}"})
    void rejectsInvalidJsonBeforeDelegating(String body) {
        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("INVALID_REQUEST");
        verifyNoInteractions(service);
    }

    @Test
    void preservesMethodAndMediaTypeErrorsWithoutInvokingService() {
        client.patch().uri(BASE).exchange().expectStatus().isEqualTo(405)
                .expectHeader().exists(HttpHeaders.ALLOW)
                .expectBody().jsonPath("$.code").isEqualTo("METHOD_NOT_ALLOWED");
        client.post().uri(BASE).contentType(MediaType.TEXT_PLAIN).bodyValue("text")
                .exchange().expectStatus().isEqualTo(415)
                .expectBody().jsonPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        verifyNoInteractions(service);
    }

    static Stream<Arguments> businessErrors() {
        return Stream.of(
                Arguments.of(new ProductValidationException(List.of(new ValidationIssue("stock", "Inválido"))),
                        400, "VALIDATION_ERROR"),
                Arguments.of(new ProductNotFoundException(), 404, "PRODUCT_NOT_FOUND"),
                Arguments.of(new DuplicateSkuException(new IllegalStateException()), 409, "SKU_ALREADY_EXISTS"),
                Arguments.of(new OptimisticLockingFailureException("stale product"), 409, "PRODUCT_CONFLICT"),
                Arguments.of(new IllegalStateException("private storage detail"), 500, "INTERNAL_ERROR"));
    }

    private static Product product() {
        return new Product(42L, "TEC-001", "Teclado", null, new BigDecimal("1.00"), 0);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC);
        }
    }
}
