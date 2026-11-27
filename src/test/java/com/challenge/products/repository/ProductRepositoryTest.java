package com.challenge.products.repository;

import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;
import io.r2dbc.spi.R2dbcException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.r2dbc.DataR2dbcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Signal;
import reactor.core.scheduler.Schedulers;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

@DataR2dbcTest
@ActiveProfiles("test")
class ProductRepositoryTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Autowired
    private ProductRepository repository;

    @BeforeEach
    void clearProducts() {
        StepVerifier.create(repository.deleteAll()).expectComplete().verify(TIMEOUT);
    }

    @Test
    void generatesIdAndReadsAllPersistedFields() {
        var original = product("TEC-001");
        var result = repository.save(original)
                .flatMap(saved -> {
                    assertThat(saved.getId()).isPositive();
                    assertThat(original.getId()).isNull();
                    return repository.findById(saved.getId());
                });

        StepVerifier.create(result)
                .assertNext(saved -> {
                    assertThat(saved.getId()).isPositive();
                    assertThat(saved.getVersion()).isZero();
                    assertThat(saved).usingRecursiveComparison().ignoringFields("id", "version").isEqualTo(original);
                })
                .expectComplete().verify(TIMEOUT);
    }

    @Test
    void acceptsUpperNumericLimitsAndNullDescription() {
        var product = new Product(null, "MAX-001", "Máximos", null,
                new BigDecimal("9999999999.99"), Integer.MAX_VALUE);

        StepVerifier.create(repository.save(product).flatMap(saved -> repository.findById(saved.getId())))
                .assertNext(saved -> {
                    assertThat(saved.getDescription()).isNull();
                    assertThat(saved.getPrice()).isEqualByComparingTo("9999999999.99");
                    assertThat(saved.getStock()).isEqualTo(Integer.MAX_VALUE);
                })
                .expectComplete().verify(TIMEOUT);
    }

    @Test
    void returnsEmptyForAnEmptyCatalogAndMissingId() {
        StepVerifier.create(repository.findAllByEstadoTrueOrderByIdAsc()).expectComplete().verify(TIMEOUT);
        StepVerifier.create(repository.findById(Long.MAX_VALUE)).expectComplete().verify(TIMEOUT);
    }

    @Test
    void listsByIdRatherThanSku() {
        var result = repository.save(product("ZZZ-001"))
                .then(repository.save(product("AAA-001")))
                .thenMany(repository.findAllByEstadoTrueOrderByIdAsc()).collectList();

        StepVerifier.create(result)
                .assertNext(products -> {
                    assertThat(products).extracting(Product::getSku).containsExactly("ZZZ-001", "AAA-001");
                    assertThat(products).extracting(Product::getId).isSorted();
                })
                .expectComplete().verify(TIMEOUT);
    }

    @Test
    void rejectsDuplicateSkuWithRecognizableConstraint() {
        var result = repository.save(product("DUP-001"))
                .then(repository.save(product("DUP-001")));

        StepVerifier.create(result)
                .expectErrorSatisfies(ProductRepositoryTest::assertSkuConflict)
                .verify(TIMEOUT);
        StepVerifier.create(repository.count()).expectNext(1L).expectComplete().verify(TIMEOUT);
    }

    @Test
    void permitsExactlyOneConcurrentInsertForTheSameSku() {
        var attempts = Flux.merge(
                repository.save(product("RACE-001")).subscribeOn(Schedulers.parallel()).materialize(),
                repository.save(product("RACE-001")).subscribeOn(Schedulers.parallel()).materialize());

        StepVerifier.create(attempts.collectList())
                .assertNext(signals -> {
                    assertThat(signals).filteredOn(Signal::isOnNext).hasSize(1);
                    assertThat(signals).filteredOn(Signal::isOnError).singleElement()
                            .satisfies(signal -> assertSkuConflict(signal.getThrowable()));
                })
                .expectComplete().verify(TIMEOUT);
        StepVerifier.create(repository.count()).expectNext(1L).expectComplete().verify(TIMEOUT);
    }

    @Test
    void replacesEveryEditableFieldAndBindsNullDescription() {
        var result = repository.save(product("OLD-001"))
                .flatMap(saved -> repository.save(saved.withDraft(new ProductDraft("NEW-001", "Reemplazo", null,
                                new BigDecimal("0.01"), 0)))
                        .then(repository.findById(saved.getId())));

        StepVerifier.create(result)
                .assertNext(saved -> {
                    assertThat(saved.getId()).isPositive();
                    assertThat(saved.getSku()).isEqualTo("NEW-001");
                    assertThat(saved.getName()).isEqualTo("Reemplazo");
                    assertThat(saved.getDescription()).isNull();
                    assertThat(saved.getPrice()).isEqualByComparingTo("0.01");
                    assertThat(saved.getStock()).isZero();
                })
                .expectComplete().verify(TIMEOUT);
    }

    @Test
    void allowsReplacingAProductWithoutChangingItsSku() {
        var result = repository.save(product("SAME-001"))
                .flatMap(saved -> repository.save(saved.withDraft(new ProductDraft(saved.getSku(), "Nuevo nombre",
                                saved.getDescription(), saved.getPrice(), saved.getStock())))
                        .then(repository.findById(saved.getId())));

        StepVerifier.create(result)
                .assertNext(saved -> assertThat(saved.getName()).isEqualTo("Nuevo nombre"))
                .expectComplete().verify(TIMEOUT);
    }

    @Test
    void keepsOriginalDataWhenReplacementConflictsWithAnotherSku() {
        var setup = repository.save(product("FIRST-001"))
                .flatMap(first -> repository.save(product("SECOND-001")).thenReturn(first));
        var result = setup.flatMap(first -> repository.save(first.withDraft(new ProductDraft("SECOND-001", "No guardar",
                        null, new BigDecimal("1.00"), 99)))
                .materialize()
                .doOnNext(signal -> {
                    assertThat(signal.isOnError()).isTrue();
                    assertSkuConflict(signal.getThrowable());
                })
                .then(repository.findById(first.getId()))
                .doOnNext(unchanged -> assertThat(unchanged).usingRecursiveComparison().isEqualTo(first)));

        StepVerifier.create(result).expectNextCount(1).expectComplete().verify(TIMEOUT);
    }

    @Test
    void retainsInactiveRowsAndFiltersThemInBothPublicQueries() {
        var result = repository.save(product("OFF-001"))
                .flatMap(saved -> repository.save(saved.withDraft(new ProductDraft(saved.getSku(), saved.getName(),
                        saved.getDescription(), saved.getPrice(), saved.getStock(), false))))
                .flatMap(inactive -> repository.findByIdAndEstadoTrue(inactive.getId()).hasElement()
                        .doOnNext(found -> assertThat(found).isFalse())
                        .then(repository.findById(inactive.getId())));

        StepVerifier.create(result).assertNext(stored -> assertThat(stored.isEstado()).isFalse())
                .expectComplete().verify(TIMEOUT);
        StepVerifier.create(repository.findAllByEstadoTrueOrderByIdAsc()).expectComplete().verify(TIMEOUT);
        StepVerifier.create(repository.count()).expectNext(1L).expectComplete().verify(TIMEOUT);
    }

    @Test
    void rejectsAStaleUpdateWithoutReactivatingAnInactiveProduct() {
        var result = repository.save(product("STALE-001"))
                .flatMap(original -> repository.save(original.withDraft(new ProductDraft(original.getSku(),
                                original.getName(), original.getDescription(), original.getPrice(), original.getStock(), false)))
                        .then(repository.save(original.withDraft(new ProductDraft(original.getSku(), "Obsoleto",
                                original.getDescription(), original.getPrice(), original.getStock(), true)))));

        StepVerifier.create(result).expectError(OptimisticLockingFailureException.class).verify(TIMEOUT);
        StepVerifier.create(repository.findAll()).assertNext(stored -> {
            assertThat(stored.isEstado()).isFalse();
            assertThat(stored.getName()).isEqualTo("Teclado mecánico");
        }).expectComplete().verify(TIMEOUT);
    }

    @Test
    void keepsSkuReservedAfterDeactivation() {
        var result = repository.save(product("RESERVED-001"))
                .flatMap(saved -> repository.save(saved.withDraft(new ProductDraft(saved.getSku(), saved.getName(),
                        saved.getDescription(), saved.getPrice(), saved.getStock(), false))))
                .then(repository.save(product("RESERVED-001")));

        StepVerifier.create(result).expectErrorSatisfies(ProductRepositoryTest::assertSkuConflict).verify(TIMEOUT);
        StepVerifier.create(repository.count()).expectNext(1L).expectComplete().verify(TIMEOUT);
    }

    @ParameterizedTest
    @MethodSource("invalidProducts")
    void enforcesDatabaseConstraints(Product invalid, String sqlState) {
        StepVerifier.create(repository.save(invalid))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(DataAccessException.class);
                    assertThat(databaseCause(error).getSqlState()).isEqualTo(sqlState);
                }).verify(TIMEOUT);
        StepVerifier.create(repository.count()).expectNext(0L).expectComplete().verify(TIMEOUT);
    }

    static Stream<Arguments> invalidProducts() {
        return Stream.of(
                Arguments.of(new Product(null, null, "Nombre", null, BigDecimal.ONE, 0), "23502"),
                Arguments.of(new Product(null, "BAD-001", null, null, BigDecimal.ONE, 0), "23502"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", null, null, 0), "23502"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", null, BigDecimal.ONE, null), "23502"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", null, BigDecimal.ZERO, 0), "23513"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", null, new BigDecimal("-0.01"), 0), "23513"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", null, BigDecimal.ONE, -1), "23513"),
                Arguments.of(new Product(null, "A".repeat(41), "Nombre", null, BigDecimal.ONE, 0), "22001"),
                Arguments.of(new Product(null, "BAD-001", "A".repeat(121), null, BigDecimal.ONE, 0), "22001"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", "A".repeat(1001), BigDecimal.ONE, 0), "22001"),
                Arguments.of(new Product(null, "BAD-001", "Nombre", null, new BigDecimal("10000000000.00"), 0), "22001"));
    }

    private static Product product(String sku) {
        return new Product(null, sku, "Teclado mecánico", "Distribución en español",
                new BigDecimal("249.90"), 10);
    }

    private static void assertSkuConflict(Throwable error) {
        assertThat(error).isInstanceOf(DataIntegrityViolationException.class);
        var databaseError = databaseCause(error);
        assertThat(databaseError.getSqlState()).isEqualTo("23505");
        assertThat(databaseError.getMessage()).containsIgnoringCase("uq_products_sku");
    }

    private static R2dbcException databaseCause(Throwable error) {
        var cause = error;
        while (cause != null && !(cause instanceof R2dbcException)) {
            cause = cause.getCause();
        }
        assertThat(cause).isInstanceOf(R2dbcException.class);
        return (R2dbcException) cause;
    }
}
