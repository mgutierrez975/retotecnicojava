package com.challenge.products.controller;

import com.challenge.products.dto.ProductInput;
import com.challenge.products.dto.ProductResponse;
import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;

public final class ProductWebMapper {

    private ProductWebMapper() {
    }

    public static ProductDraft toDraft(ProductInput input) {
        return new ProductDraft(input.sku(), input.name(), input.description(), input.price(), input.stock(),
                input.estado());
    }

    public static ProductResponse toResponse(Product product) {
        return new ProductResponse(product.getId(), product.getSku(), product.getName(), product.getDescription(),
                product.getPrice(), product.getStock(), product.isEstado());
    }
}
