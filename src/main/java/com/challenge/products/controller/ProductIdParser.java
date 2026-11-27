package com.challenge.products.controller;

import com.challenge.products.exception.ProductValidationException;
import com.challenge.products.model.ValidationIssue;
import java.util.List;

public final class ProductIdParser {

    private ProductIdParser() {
    }

    public static long parse(String value) {
        try {
            var id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException error) {
            throw invalidId();
        }
        throw invalidId();
    }

    private static ProductValidationException invalidId() {
        return new ProductValidationException(List.of(
                new ValidationIssue("id", "Debe ser un entero positivo dentro del rango int64")));
    }
}
