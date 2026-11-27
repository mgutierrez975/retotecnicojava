package com.challenge.products.dto;

import java.math.BigDecimal;

public record ProductResponse(Long id, String sku, String name, String description, BigDecimal price, Integer stock,
                              boolean estado) {
}
