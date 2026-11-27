package com.challenge.products.model;

import java.math.BigDecimal;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

@Table("products")
@Getter
public final class Product {

    @Id
    private final Long id;
    private final String sku;
    private final String name;
    private final String description;
    private final BigDecimal price;
    private final Integer stock;
    private final boolean estado;
    @Version
    private final Long version;

    public Product(Long id, String sku, String name, String description, BigDecimal price, Integer stock) {
        this(id, sku, name, description, price, stock, true, null);
    }

    public Product(Long id, String sku, String name, String description, BigDecimal price, Integer stock,
                   boolean estado) {
        this(id, sku, name, description, price, stock, estado, null);
    }

    @PersistenceCreator
    public Product(Long id, String sku, String name, String description, BigDecimal price, Integer stock,
                   boolean estado, Long version) {
        this.id = id;
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.price = price;
        this.stock = stock;
        this.estado = estado;
        this.version = version;
    }

    public Product withId(Long id) {
        return new Product(id, sku, name, description, price, stock, estado, version);
    }

    public Product withDraft(ProductDraft draft) {
        return new Product(id, draft.sku(), draft.name(), draft.description(), draft.price(), draft.stock(),
                draft.estado() == null ? estado : draft.estado(), version);
    }

    public Product deactivate() {
        return new Product(id, sku, name, description, price, stock, false, version);
    }
}
