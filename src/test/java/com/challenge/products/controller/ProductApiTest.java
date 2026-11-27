package com.challenge.products.controller;

import com.challenge.products.dto.ProductResponse;
import com.challenge.products.repository.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductApiTest {

    private static final String BASE = "/api/v1/products";

    @Autowired
    private WebTestClient client;

    @Autowired
    private ProductRepository repository;

    @LocalServerPort
    private int port;

    @BeforeEach
    void clearProducts() {
        StepVerifier.create(repository.deleteAll()).expectComplete().verify(Duration.ofSeconds(10));
    }

    @Test
    void completesCrudWithNormalizedValuesAndUsableLocation() {
        var body = payload().put("sku", " tec-001 ").put("name", " Teclado mecánico ")
                .put("description", " Español ");
        var result = client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isCreated()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody(ProductResponse.class).returnResult();
        var created = result.getResponseBody();
        assertThat(created).isNotNull();
        assertThat(created.id()).isPositive();
        assertThat(created.estado()).isTrue();
        assertThat(created.sku()).isEqualTo("TEC-001");
        assertThat(created.name()).isEqualTo("Teclado mecánico");
        assertThat(created.description()).isEqualTo("Español");
        var location = result.getResponseHeaders().getFirst(HttpHeaders.LOCATION);
        assertThat(location).isEqualTo(BASE + "/" + created.id());

        client.get().uri(location).exchange().expectStatus().isOk()
                .expectBody(ProductResponse.class).isEqualTo(created);
        client.get().uri(BASE).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].id").isEqualTo(created.id());

        var replacement = payload().put("name", "Reemplazo").put("stock", 0);
        replacement.remove("description");
        client.put().uri(location).contentType(MediaType.APPLICATION_JSON).bodyValue(replacement)
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(created.id())
                .jsonPath("$.name").isEqualTo("Reemplazo")
                .jsonPath("$.stock").isEqualTo(0)
                .consumeWith(response -> assertThat(new String(response.getResponseBody(),
                        java.nio.charset.StandardCharsets.UTF_8)).contains("\"description\":null"));

        client.put().uri(location).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(replacement.put("estado", false))
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.estado").isEqualTo(false);
        client.get().uri(location).exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("PRODUCT_NOT_FOUND");
        client.put().uri(location).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(replacement.putNull("estado"))
                .exchange().expectStatus().isNotFound();
        client.delete().uri(location).exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("PRODUCT_NOT_FOUND");
        client.get().uri(BASE).exchange().expectStatus().isOk().expectBody().json("[]");
        StepVerifier.create(repository.findById(created.id())).assertNext(stored -> {
            assertThat(stored.isEstado()).isFalse();
            assertThat(stored.getName()).isEqualTo("Reemplazo");
        }).expectComplete().verify(Duration.ofSeconds(10));
        assertCount(1);
    }

    @Test
    void listsByIdAndReturnsAnEmptyArrayInitially() {
        client.get().uri(BASE).exchange().expectStatus().isOk().expectBody().json("[]");
        var first = create(payload().put("sku", "ZZZ-001"));
        var second = create(payload().put("sku", "AAA-001"));

        client.get().uri(BASE).exchange().expectStatus().isOk()
                .expectBodyList(ProductResponse.class).contains(first, second)
                .consumeWith(result -> assertThat(result.getResponseBody())
                        .extracting(ProductResponse::id).containsExactly(first.id(), second.id()));
    }

    @Test
    void rejectsEquivalentSkuAndRetainsOriginalOnReplacementConflict() {
        var original = create(payload());
        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("sku", " tec-001 ")).exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("SKU_ALREADY_EXISTS");
        var other = create(payload().put("sku", "OTHER-001"));

        client.put().uri(BASE + "/" + original.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("sku", other.sku()).put("name", "No guardar").put("stock", 99))
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("SKU_ALREADY_EXISTS");
        client.get().uri(BASE + "/" + original.id()).exchange().expectStatus().isOk()
                .expectBody(ProductResponse.class).isEqualTo(original);
        assertCount(2);
    }

    @Test
    void validatesBeforeLookingUpAnIdAndDoesNotUpsert() {
        create(payload());
        client.put().uri(BASE + "/" + Long.MAX_VALUE).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload()).exchange().expectStatus().isNotFound()
                .expectBody().jsonPath("$.code").isEqualTo("PRODUCT_NOT_FOUND");
        client.put().uri(BASE + "/" + Long.MAX_VALUE).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("price", 0)).exchange().expectStatus().isBadRequest()
                .expectBody().jsonPath("$.code").isEqualTo("VALIDATION_ERROR");
        assertCount(1);
    }

    @Test
    void preservesAllFieldsAfterInvalidReplacement() {
        var original = create(payload());
        client.put().uri(BASE + "/" + original.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("name", "No guardar").put("stock", -1))
                .exchange().expectStatus().isBadRequest();
        client.get().uri(BASE + "/" + original.id()).exchange().expectStatus().isOk()
                .expectBody(ProductResponse.class).isEqualTo(original);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "9223372036854775808"})
    void validatesIdForEveryItemOperation(String id) {
        var uri = BASE + "/" + id;
        client.get().uri(uri).exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.violations[0].field").isEqualTo("id");
        client.put().uri(uri).contentType(MediaType.APPLICATION_JSON).bodyValue(payload())
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_ERROR");
        client.delete().uri(uri).exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_ERROR");
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void rejectsInvalidFieldsOnCreateAndReplace(String body, String field) {
        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_ERROR")
                .jsonPath("$.violations[*].field").value(fields -> assertThat(((List<?>) fields).contains(field)).isTrue());
        client.put().uri(BASE + "/" + Long.MAX_VALUE).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("VALIDATION_ERROR");
        assertCount(0);
    }

    @ParameterizedTest
    @MethodSource("invalidJson")
    void rejectsMalformedOrCoercedJsonOnCreateAndReplace(String body) {
        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                .jsonPath("$.violations").isEmpty();
        client.put().uri(BASE + "/1").contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isBadRequest().expectBody()
                .jsonPath("$.code").isEqualTo("INVALID_REQUEST");
        assertCount(0);
    }

    @Test
    void acceptsLimitsAfterTrimmingAndNormalizesBlankDescription() {
        var body = payload().put("sku", " " + "A".repeat(40) + " ")
                .put("name", " " + "N".repeat(120) + " ")
                .put("description", " " + "D".repeat(1000) + " ")
                .put("price", new BigDecimal("9999999999.99")).put("stock", Integer.MAX_VALUE);
        var created = create(body);
        assertThat(created.sku()).hasSize(40);
        assertThat(created.name()).hasSize(120);
        assertThat(created.description()).hasSize(1000);
        assertThat(created.price()).isEqualByComparingTo("9999999999.99");

        var minimum = create(payload().put("sku", "MIN-001").put("description", " \t ")
                .put("price", new BigDecimal("0.01")).put("stock", 0));
        assertThat(minimum.description()).isNull();
        assertThat(minimum.price()).isEqualByComparingTo("0.01");
    }

    @Test
    void createsWithoutDescriptionOrWithExplicitNull() {
        var omitted = payload();
        omitted.remove("description");
        assertThat(create(omitted).description()).isNull();
        assertThat(create(payload().put("sku", "NULL-001").putNull("description")).description()).isNull();
    }

    @Test
    void standardizesPreControllerErrorsAndPreservesAllow() {
        client.post().uri(BASE).contentType(MediaType.TEXT_PLAIN).bodyValue("text")
                .exchange().expectStatus().isEqualTo(415).expectBody()
                .jsonPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        client.put().uri(BASE + "/1").contentType(MediaType.TEXT_PLAIN).bodyValue("text")
                .exchange().expectStatus().isEqualTo(415).expectBody()
                .jsonPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        client.patch().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(payload())
                .exchange().expectStatus().isEqualTo(405).expectHeader().exists(HttpHeaders.ALLOW)
                .expectBody().jsonPath("$.code").isEqualTo("METHOD_NOT_ALLOWED");
        client.get().uri(BASE + "/missing?token=private").exchange().expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON).expectBody()
                .jsonPath("$.path").isEqualTo(BASE + "/missing")
                .jsonPath("$.status").isEqualTo(400)
                .jsonPath("$.message").isNotEmpty()
                .jsonPath("$.timestamp").value(value -> assertThat(Instant.parse((String) value)).isNotNull());
        client.get().uri("/unknown").exchange().expectStatus().isNotFound();
    }

    @Test
    void concurrentEquivalentSkuRequestsProduceOneCreatedAndOneConflict() {
        var webClient = WebClient.create("http://localhost:" + port);
        var requests = Flux.just(" race-001 ", "RACE-001")
                .flatMap(sku -> webClient.post().uri(BASE).contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(payload().put("sku", sku))
                        .exchangeToMono(response -> response.bodyToMono(JsonNode.class)
                                .map(body -> new Attempt(response.statusCode().value(), body))), 2);

        StepVerifier.create(requests.collectList())
                .assertNext(results -> {
                    assertThat(results).extracting(Attempt::status).containsExactlyInAnyOrder(201, 409);
                    assertThat(results).filteredOn(attempt -> attempt.status() == 409).singleElement()
                            .satisfies(attempt -> assertThat(attempt.body().path("code").asText())
                                    .isEqualTo("SKU_ALREADY_EXISTS"));
                })
                .expectComplete().verify(Duration.ofSeconds(10));
        assertCount(1);
    }

    @Test
    void listsOnlyActiveProductsWhenTheDatabaseContainsBothStates() {
        var active = create(payload().put("sku", "ACTIVE-001").put("estado", true));
        var inactive = create(payload().put("sku", "INACTIVE-001").put("estado", false));

        assertThat(inactive.estado()).isFalse();
        client.get().uri(BASE).exchange().expectStatus().isOk()
                .expectBodyList(ProductResponse.class).hasSize(1).contains(active);
        client.get().uri(BASE + "/" + inactive.id()).exchange().expectStatus().isNotFound();
        assertCount(2);
    }

    @Test
    void retainsStateWhenPutOmitsItOrSendsNull() {
        var created = create(payload().putNull("estado"));
        assertThat(created.estado()).isTrue();

        client.put().uri(BASE + "/" + created.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().putNull("estado")).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.estado").isEqualTo(true);
        client.put().uri(BASE + "/" + created.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.estado").isEqualTo(true);
    }

    @Test
    void reservesTheSkuOfAnInactiveProduct() {
        var created = create(payload());
        client.put().uri(BASE + "/" + created.id()).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("estado", false)).exchange().expectStatus().isOk();

        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(payload())
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("SKU_ALREADY_EXISTS");
        assertCount(1);
    }

    @Test
    void deleteByIdOnlyDeactivatesAndPreservesTheStoredProduct() {
        var created = create(payload());

        client.delete().uri(BASE + "/" + created.id()).exchange()
                .expectStatus().isNoContent().expectBody().isEmpty();

        StepVerifier.create(repository.findById(created.id())).assertNext(stored -> {
            assertThat(stored.isEstado()).isFalse();
            assertThat(stored.getId()).isEqualTo(created.id());
            assertThat(stored.getSku()).isEqualTo(created.sku());
            assertThat(stored.getName()).isEqualTo(created.name());
            assertThat(stored.getDescription()).isEqualTo(created.description());
            assertThat(stored.getPrice()).isEqualByComparingTo(created.price());
            assertThat(stored.getStock()).isEqualTo(created.stock());
        }).expectComplete().verify(Duration.ofSeconds(10));
        assertCount(1);
        client.get().uri(BASE).exchange().expectStatus().isOk().expectBody().json("[]");
        client.get().uri(BASE + "/" + created.id()).exchange().expectStatus().isNotFound();
        client.delete().uri(BASE + "/" + created.id()).exchange().expectStatus().isNotFound();
        client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(payload())
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("SKU_ALREADY_EXISTS");
    }

    @Test
    void reactivatesADeletedProductWithPutAndMakesItVisibleAgain() {
        var created = create(payload());
        var uri = BASE + "/" + created.id();
        client.delete().uri(uri).exchange().expectStatus().isNoContent();
        client.get().uri(uri).exchange().expectStatus().isNotFound();
        client.get().uri(BASE).exchange().expectStatus().isOk().expectBody().json("[]");

        client.put().uri(uri).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("estado", true)).exchange().expectStatus().isOk()
                .expectBody(ProductResponse.class).isEqualTo(created);

        client.get().uri(uri).exchange().expectStatus().isOk()
                .expectBody(ProductResponse.class).isEqualTo(created);
        client.get().uri(BASE).exchange().expectStatus().isOk()
                .expectBodyList(ProductResponse.class).hasSize(1).contains(created);
        assertCount(1);
        StepVerifier.create(repository.findById(created.id())).assertNext(stored -> {
            assertThat(stored.isEstado()).isTrue();
            assertThat(stored.getVersion()).isEqualTo(2L);
        }).expectComplete().verify(Duration.ofSeconds(10));
    }

    @Test
    void failedReactivationDoesNotChangeTheInactiveProduct() {
        var created = create(payload());
        var other = create(payload().put("sku", "OTHER-001"));
        var uri = BASE + "/" + created.id();
        client.delete().uri(uri).exchange().expectStatus().isNoContent();

        client.put().uri(uri).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("estado", true).put("stock", -1))
                .exchange().expectStatus().isBadRequest();
        client.put().uri(uri).contentType(MediaType.APPLICATION_JSON)
                .bodyValue(payload().put("estado", true).put("sku", other.sku()))
                .exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.code").isEqualTo("SKU_ALREADY_EXISTS");

        client.get().uri(uri).exchange().expectStatus().isNotFound();
        StepVerifier.create(repository.findById(created.id())).assertNext(stored -> {
            assertThat(stored.isEstado()).isFalse();
            assertThat(stored.getSku()).isEqualTo(created.sku());
            assertThat(stored.getStock()).isEqualTo(created.stock());
            assertThat(stored.getVersion()).isEqualTo(1L);
        }).expectComplete().verify(Duration.ofSeconds(10));
        assertCount(2);
    }

    static Stream<Arguments> invalidFields() {
        var nodes = JsonNodeFactory.instance;
        var values = Stream.of(
                Arguments.of("sku", nodes.nullNode()), Arguments.of("sku", nodes.textNode("AB")),
                Arguments.of("sku", nodes.textNode(" ")), Arguments.of("sku", nodes.textNode("BAD SKU")),
                Arguments.of("sku", nodes.textNode("A".repeat(41))),
                Arguments.of("name", nodes.nullNode()), Arguments.of("name", nodes.textNode(" ")),
                Arguments.of("name", nodes.textNode("A".repeat(121))),
                Arguments.of("description", nodes.textNode("A".repeat(1001))),
                Arguments.of("price", nodes.nullNode()), Arguments.of("price", nodes.numberNode(BigDecimal.ZERO)),
                Arguments.of("price", nodes.numberNode(new BigDecimal("-1.00"))),
                Arguments.of("price", nodes.numberNode(new BigDecimal("1.001"))),
                Arguments.of("price", nodes.numberNode(new BigDecimal("1.000"))),
                Arguments.of("price", nodes.numberNode(new BigDecimal("10000000000.00"))),
                Arguments.of("stock", nodes.nullNode()), Arguments.of("stock", nodes.numberNode(-1)))
                .map(arguments -> {
                    var field = (String) arguments.get()[0];
                    var body = payload();
                    body.set(field, (JsonNode) arguments.get()[1]);
                    return Arguments.of(body.toString(), field);
                });
        var missing = Stream.of("sku", "name", "price", "stock").map(field -> {
            var body = payload();
            body.remove(field);
            return Arguments.of(body.toString(), field);
        });
        return Stream.concat(values, missing);
    }

    static Stream<String> invalidJson() {
        return Stream.of("", "{", "null", "[]",
                payload().put("price", "1.00").toString(), payload().put("stock", "1").toString(),
                payload().put("price", "").toString(), payload().put("stock", "").toString(),
                payload().put("stock", 1.5).toString(), payload().put("stock", 2147483648L).toString(),
                payload().put("id", 1).toString(), payload().put("unknown", "value").toString(),
                payload().put("sku", 123).toString(), payload().put("name", 123).toString(),
                payload().put("description", true).toString(), payload().put("price", true).toString(),
                payload().put("estado", 0).toString(), payload().put("estado", 1).toString(),
                payload().put("estado", 0.5).toString(), payload().put("estado", "false").toString(),
                payload().put("estado", "").toString(), payload().put("version", 0).toString());
    }

    private ProductResponse create(ObjectNode body) {
        return client.post().uri(BASE).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isCreated().expectBody(ProductResponse.class)
                .returnResult().getResponseBody();
    }

    private void assertCount(long count) {
        StepVerifier.create(repository.count()).expectNext(count).expectComplete().verify(Duration.ofSeconds(10));
    }

    private static ObjectNode payload() {
        return JsonNodeFactory.instance.objectNode().put("sku", "TEC-001").put("name", "Teclado")
                .put("description", "Español").put("price", new BigDecimal("249.90")).put("stock", 10);
    }

    private record Attempt(int status, JsonNode body) {
    }
}
