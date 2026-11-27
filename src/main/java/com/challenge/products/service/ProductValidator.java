package com.challenge.products.service;

import com.challenge.products.exception.ProductValidationException;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.model.ValidationIssue;
import jakarta.validation.Validator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ProductValidator {

    private final Validator validator;

    public ProductValidator(Validator validator) {
        this.validator = validator;
    }

    public void validate(ProductDraft draft) {
        var issues = validator.validate(draft).stream()
                .map(violation -> new ValidationIssue(violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        if (!issues.isEmpty()) {
            throw new ProductValidationException(issues);
        }
    }

    public void validateId(long id) {
        if (id <= 0) {
            throw new ProductValidationException(List.of(new ValidationIssue("id", "Debe ser un entero positivo")));
        }
    }
}
