package com.challenge.products.dto;

import java.math.BigDecimal;

public record ProductInput(String sku, String name, String description, BigDecimal price, Integer stock,
                           Boolean estado) {
}
