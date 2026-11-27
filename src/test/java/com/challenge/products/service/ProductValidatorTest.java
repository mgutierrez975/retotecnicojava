package com.challenge.products.service;

import com.challenge.products.exception.ProductValidationException;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.model.ValidationIssue;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.Locale;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductValidatorTest {

    private static ValidatorFactory factory;
    private static ProductValidator validator;

    @BeforeAll
    static void openValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = new ProductValidator(factory.getValidator());
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    @ResourceLock("default-locale")
    void normalizesSkuIndependentlyOfTheDefaultLocale() {
        var previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            var draft = new ProductDraft(" idi-001 ", " Teclado ", " \t ", BigDecimal.ONE, 0);
            assertThatCode(() -> validator.validate(draft)).doesNotThrowAnyException();
            assertThat(draft.sku()).isEqualTo("IDI-001");
            assertThat(draft.name()).isEqualTo("Teclado");
            assertThat(draft.description()).isNull();
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void keepsAllMandatoryViolationsIncludingNullNumericFields() {
        var invalid = new ProductDraft(null, null, null, null, null);
        assertThatThrownBy(() -> validator.validate(invalid))
                .isInstanceOfSatisfying(ProductValidationException.class, error ->
                        assertThat(error.getViolations()).extracting(ValidationIssue::field)
                                .contains("sku", "name", "price", "stock"));
    }

    @Test
    void rejectsExcessPriceScaleWithoutRoundingIt() {
        var invalid = new ProductDraft("TEC-001", "Teclado", null, new BigDecimal("1.000"), 0);
        assertThatThrownBy(() -> validator.validate(invalid))
                .isInstanceOfSatisfying(ProductValidationException.class, error ->
                        assertThat(error.getViolations()).extracting(ValidationIssue::field).contains("price"));
        assertThat(invalid.price().scale()).isEqualTo(3);
    }

    @Test
    void measuresNamesInUtf16AndAcceptsTheExactBoundary() {
        var boundary = new ProductDraft("TEC-001", "😀".repeat(60), null, BigDecimal.ONE, 0);
        var overLimit = new ProductDraft("TEC-001", "😀".repeat(61), null, BigDecimal.ONE, 0);
        assertThatCode(() -> validator.validate(boundary)).doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validate(overLimit)).isInstanceOf(ProductValidationException.class);
    }
}
