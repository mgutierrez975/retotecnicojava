package com.challenge.products.exception;

import com.challenge.products.model.ValidationIssue;
import java.util.List;

public class ProductValidationException extends RuntimeException {

    private final List<ValidationIssue> violations;

    public ProductValidationException(List<ValidationIssue> violations) {
        super("La solicitud contiene valores inválidos");
        this.violations = List.copyOf(violations);
    }

    public List<ValidationIssue> getViolations() {
        return violations;
    }
}
