package com.challenge.products.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

public record ProductDraft(
        @NotBlank(message = "El SKU es obligatorio")
        @Size(min = 3, max = 40, message = "Debe tener entre 3 y 40 caracteres")
        @Pattern(regexp = "[A-Z0-9-]{3,40}", message = "Solo admite letras ASCII, dígitos y guiones") String sku,
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 120, message = "No debe superar 120 caracteres") String name,
        @Size(max = 1000, message = "No debe superar 1000 caracteres") String description,
        @NotNull(message = "El precio es obligatorio")
        @DecimalMin(value = "0.01", message = "Debe ser mayor o igual que 0.01")
        @DecimalMax(value = "9999999999.99", message = "No debe superar 9999999999.99")
        @Digits(integer = 10, fraction = 2, message = "Admite hasta 10 enteros y 2 decimales") BigDecimal price,
        @NotNull(message = "El stock es obligatorio")
        @Min(value = 0, message = "Debe ser mayor o igual que cero") Integer stock,
        Boolean estado) {

    public ProductDraft(String sku, String name, String description, BigDecimal price, Integer stock) {
        this(sku, name, description, price, stock, null);
    }

    public ProductDraft {
        sku = Optional.ofNullable(sku).map(String::strip).map(value -> value.toUpperCase(Locale.ROOT))
                .orElse(null);
        name = Optional.ofNullable(name).map(String::strip).orElse(null);
        description = Optional.ofNullable(description).map(String::strip).filter(value -> !value.isEmpty())
                .orElse(null);
    }
}
