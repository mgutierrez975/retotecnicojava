package com.challenge.products.service;

import com.challenge.products.exception.DuplicateSkuException;
import com.challenge.products.exception.ProductNotFoundException;
import com.challenge.products.exception.ProductValidationException;
import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.repository.ProductRepository;
import io.r2dbc.spi.R2dbcDataIntegrityViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static ValidatorFactory validationFactory;

    @Mock
    private ProductRepository repository;

    private ProductService service;

    @BeforeAll
    static void openValidator() {
        validationFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidator() {
        validationFactory.close();
    }

    @BeforeEach
    void createService() {
        service = new ProductService(repository, new ProductValidator(validationFactory.getValidator()));
    }

    @Test
    void defersCreateAndPersistsOnlyNormalizedValuesWithoutAnId() {
        when(repository.save(any(Product.class))).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0, Product.class).withId(10L)));
        var result = service.create(new ProductDraft(" tec-001 ", " Teclado ", " \t ",
                new BigDecimal("1.00"), 0));
        verifyNoInteractions(repository);

        StepVerifier.create(result).assertNext(product -> {
            assertThat(product.getId()).isEqualTo(10L);
            assertThat(product.getSku()).isEqualTo("TEC-001");
            assertThat(product.getName()).isEqualTo("Teclado");
            assertThat(product.getDescription()).isNull();
        }).expectComplete().verify(TIMEOUT);

        var saved = ArgumentCaptor.forClass(Product.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getId()).isNull();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void rejectsInvalidCreateAndReplaceWithoutAnyRepositoryCalls() {
        var invalid = new ProductDraft("AB", " ", null, BigDecimal.ZERO, -1);
        var create = service.create(invalid);
        var replace = service.replace(10L, invalid);
        verifyNoInteractions(repository);

        StepVerifier.create(create).expectError(ProductValidationException.class).verify(TIMEOUT);
        StepVerifier.create(replace).expectError(ProductValidationException.class).verify(TIMEOUT);
        verifyNoInteractions(repository);
    }

    @Test
    void translatesNestedSkuConstraintOnCreateAndKeepsTheCause() {
        var failure = skuConflict();
        when(repository.save(any())).thenReturn(Mono.error(failure));

        StepVerifier.create(service.create(draft()))
                .expectErrorSatisfies(error -> assertThat(error).isInstanceOf(DuplicateSkuException.class)
                        .hasCause(failure))
                .verify(TIMEOUT);
    }

    @ParameterizedTest
    @MethodSource("otherFailures")
    void propagatesOtherWriteFailuresWithoutChangingTheirMeaning(Throwable failure) {
        when(repository.save(any())).thenReturn(Mono.error(failure));

        StepVerifier.create(service.create(draft())).expectErrorMatches(error -> error == failure).verify(TIMEOUT);
    }

    @Test
    void defersListingAndPreservesRepositoryOrder() {
        var first = product(1L);
        var second = product(2L);
        when(repository.findAllByEstadoTrueOrderByIdAsc()).thenReturn(Flux.just(first, second));
        var result = service.findAll();
        verifyNoInteractions(repository);

        StepVerifier.create(result).expectNext(first, second).expectComplete().verify(TIMEOUT);
    }

    @Test
    void propagatesAListFailureEvenAfterEmittingAnItem() {
        var first = product(1L);
        var failure = new IllegalStateException("storage failure");
        when(repository.findAllByEstadoTrueOrderByIdAsc()).thenReturn(Flux.just(first).concatWith(Mono.error(failure)));

        StepVerifier.create(service.findAll()).expectNext(first)
                .expectErrorMatches(error -> error == failure).verify(TIMEOUT);
    }

    @Test
    void emitsAnEmptyCatalogWithoutInventingAProduct() {
        when(repository.findAllByEstadoTrueOrderByIdAsc()).thenReturn(Flux.empty());
        StepVerifier.create(service.findAll()).expectComplete().verify(TIMEOUT);
    }

    @Test
    void returnsExistingProductAndMapsMissingIdToNotFound() {
        var existing = product(10L);
        when(repository.findByIdAndEstadoTrue(10L)).thenReturn(Mono.just(existing));
        when(repository.findByIdAndEstadoTrue(11L)).thenReturn(Mono.empty());

        StepVerifier.create(service.findById(10L)).expectNext(existing).expectComplete().verify(TIMEOUT);
        StepVerifier.create(service.findById(11L)).expectError(ProductNotFoundException.class).verify(TIMEOUT);
    }

    @Test
    void propagatesReadFailureWithoutConvertingItToNotFound() {
        var failure = new IllegalStateException("storage failure");
        when(repository.findByIdAndEstadoTrue(10L)).thenReturn(Mono.error(failure));

        StepVerifier.create(service.findById(10L)).expectErrorMatches(error -> error == failure).verify(TIMEOUT);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsInvalidIdsBeforeAnyReadOrWrite(long id) {
        StepVerifier.create(service.findById(id)).expectError(ProductValidationException.class).verify(TIMEOUT);
        StepVerifier.create(service.replace(id, draft())).expectError(ProductValidationException.class).verify(TIMEOUT);
        StepVerifier.create(service.deactivate(id)).expectError(ProductValidationException.class).verify(TIMEOUT);
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TEC-001", "NEW-001"})
    void replacesAllFieldsPreservingIdWithOneSave(String sku) {
        var replacement = new ProductDraft(sku, "Nuevo", null, new BigDecimal("9.99"), 5);
        when(repository.findById(10L)).thenReturn(Mono.just(product(10L)));
        when(repository.save(any(Product.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(service.replace(10L, replacement)).assertNext(product -> {
            assertThat(product.getId()).isEqualTo(10L);
            assertThat(product.getSku()).isEqualTo(sku);
            assertThat(product.getName()).isEqualTo("Nuevo");
            assertThat(product.getDescription()).isNull();
            assertThat(product.getPrice()).isEqualByComparingTo("9.99");
            assertThat(product.getStock()).isEqualTo(5);
        }).expectComplete().verify(TIMEOUT);

        verify(repository).findById(10L);
        var saved = ArgumentCaptor.forClass(Product.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getId()).isEqualTo(10L);
        assertThat(saved.getValue().isEstado()).isTrue();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void doesNotReplaceOrInsertAnIdThatDoesNotExist() {
        when(repository.findById(10L)).thenReturn(Mono.empty());

        StepVerifier.create(service.replace(10L, draft()))
                .expectError(ProductNotFoundException.class).verify(TIMEOUT);
        verify(repository).findById(10L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void propagatesConcurrentReplacementConflict() {
        stubReplacement(Mono.error(new OptimisticLockingFailureException("stale product")));

        StepVerifier.create(service.replace(10L, draft()))
                .expectError(OptimisticLockingFailureException.class).verify(TIMEOUT);
        verify(repository).save(any(Product.class));
    }

    @Test
    void translatesSkuConflictOnReplaceWithoutAttemptingAnotherWrite() {
        var failure = skuConflict();
        stubReplacement(Mono.error(failure));

        StepVerifier.create(service.replace(10L, draft()))
                .expectErrorSatisfies(error -> assertThat(error).isInstanceOf(DuplicateSkuException.class)
                        .hasCause(failure))
                .verify(TIMEOUT);
        verify(repository).findById(10L);
        verify(repository).save(any(Product.class));
        verifyNoMoreInteractions(repository);
    }

    @Test
    void propagatesUnrecognizedReplacementFailure() {
        var failure = new IllegalStateException("storage failure");
        stubReplacement(Mono.error(failure));
        StepVerifier.create(service.replace(10L, draft()))
                .expectErrorMatches(error -> error == failure).verify(TIMEOUT);
    }

    @Test
    void deactivatesWithAnUpdatePreservingIdAndVersion() {
        var existing = new Product(10L, "TEC-001", "Teclado", "Español", new BigDecimal("1.00"), 0, true, 3L);
        when(repository.findById(10L)).thenReturn(Mono.just(existing));
        when(repository.save(any(Product.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        var inactive = new ProductDraft("TEC-001", "Teclado", "Español", new BigDecimal("1.00"), 0, false);

        StepVerifier.create(service.replace(10L, inactive)).assertNext(product -> {
            assertThat(product.isEstado()).isFalse();
            assertThat(product.getId()).isEqualTo(10L);
            assertThat(product.getVersion()).isEqualTo(3L);
        }).expectComplete().verify(TIMEOUT);
        verify(repository).findById(10L);
        verify(repository).save(any(Product.class));
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void createsWithTheRequestedState(boolean estado) {
        when(repository.save(any(Product.class))).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0, Product.class).withId(10L)));
        var draft = new ProductDraft("TEC-001", "Teclado", null, BigDecimal.ONE, 0, estado);

        StepVerifier.create(service.create(draft)).assertNext(product ->
                assertThat(product.isEstado()).isEqualTo(estado)).expectComplete().verify(TIMEOUT);
    }

    @Test
    void defersDeactivationAndPreservesAllFieldsAndVersion() {
        var existing = new Product(10L, "TEC-001", "Teclado", "Español", new BigDecimal("1.00"), 7, true, 3L);
        when(repository.findByIdAndEstadoTrue(10L)).thenReturn(Mono.just(existing));
        when(repository.save(any(Product.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        var result = service.deactivate(10L);
        verifyNoInteractions(repository);

        StepVerifier.create(result).expectComplete().verify(TIMEOUT);

        var saved = ArgumentCaptor.forClass(Product.class);
        verify(repository).findByIdAndEstadoTrue(10L);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue()).usingRecursiveComparison().ignoringFields("estado").isEqualTo(existing);
        assertThat(saved.getValue().isEstado()).isFalse();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void doesNotWriteWhenDeactivatingAMissingOrInactiveProduct() {
        when(repository.findByIdAndEstadoTrue(10L)).thenReturn(Mono.empty());

        StepVerifier.create(service.deactivate(10L)).expectError(ProductNotFoundException.class).verify(TIMEOUT);

        verify(repository).findByIdAndEstadoTrue(10L);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @MethodSource("deactivationFailures")
    void propagatesDeactivationWriteFailures(Throwable failure) {
        when(repository.findByIdAndEstadoTrue(10L)).thenReturn(Mono.just(product(10L)));
        when(repository.save(any(Product.class))).thenReturn(Mono.error(failure));

        StepVerifier.create(service.deactivate(10L)).expectErrorMatches(error -> error == failure).verify(TIMEOUT);
    }

    @Test
    void reactivatesAnInactiveProductWithExplicitTruePreservingIdAndVersion() {
        var inactive = new Product(10L, "TEC-001", "Teclado", "Español", BigDecimal.ONE, 7, false, 3L);
        when(repository.findById(10L)).thenReturn(Mono.just(inactive));
        when(repository.save(any(Product.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        var draft = new ProductDraft("TEC-001", "Teclado", "Español", BigDecimal.ONE, 7, true);
        var result = service.replace(10L, draft);
        verifyNoInteractions(repository);

        StepVerifier.create(result).assertNext(saved -> {
            assertThat(saved.isEstado()).isTrue();
            assertThat(saved).usingRecursiveComparison().ignoringFields("estado").isEqualTo(inactive);
        }).expectComplete().verify(TIMEOUT);
        verify(repository).findById(10L);
        verify(repository).save(any(Product.class));
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @MethodSource("inactiveStatesWithoutReactivation")
    void doesNotEditAnInactiveProductWithoutExplicitReactivation(Boolean estado) {
        when(repository.findById(10L)).thenReturn(Mono.just(
                new Product(10L, "TEC-001", "Teclado", "Español", BigDecimal.ONE, 7, false, 3L)));
        var draft = new ProductDraft("TEC-001", "Teclado", "Español", BigDecimal.ONE, 7, estado);

        StepVerifier.create(service.replace(10L, draft)).expectError(ProductNotFoundException.class).verify(TIMEOUT);
        verify(repository).findById(10L);
        verifyNoMoreInteractions(repository);
    }

    static Stream<Boolean> inactiveStatesWithoutReactivation() {
        return Stream.of(null, false);
    }

    static Stream<Throwable> deactivationFailures() {
        return Stream.of(new IllegalStateException("storage failure"),
                new OptimisticLockingFailureException("stale product"));
    }

    static Stream<Throwable> otherFailures() {
        return Stream.of(
                new IllegalStateException("storage failure"),
                new DataIntegrityViolationException("unrecognized integrity error"),
                new R2dbcDataIntegrityViolationException("uq_products_sku", "23513", 23513),
                new R2dbcDataIntegrityViolationException("other_constraint", "23505", 23505),
                new R2dbcDataIntegrityViolationException(null, "23505", 23505));
    }

    private void stubReplacement(Mono<Product> result) {
        when(repository.findById(10L)).thenReturn(Mono.just(product(10L)));
        when(repository.save(any(Product.class))).thenReturn(result);
    }

    private static Throwable skuConflict() {
        return new DataIntegrityViolationException("write failed",
                new R2dbcDataIntegrityViolationException("PUBLIC.UQ_PRODUCTS_SKU_INDEX", "23505", 23505));
    }

    private static ProductDraft draft() {
        return new ProductDraft("TEC-001", "Teclado", "Español", new BigDecimal("1.00"), 0);
    }

    private static Product product(long id) {
        return new Product(id, "TEC-001", "Teclado", "Español", new BigDecimal("1.00"), 0);
    }
}
