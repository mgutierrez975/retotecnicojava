package com.challenge.products.repository;

import com.challenge.products.model.Product;
import java.math.BigDecimal;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProductRepository extends ReactiveCrudRepository<Product, Long> {

    Flux<Product> findAllByOrderByIdAsc();

    @Modifying
    @Query("""
            UPDATE products
            SET sku = :sku, name = :name, description = :description,
                price = :price, stock = :stock
            WHERE id = :id
            """)
    Mono<Integer> replaceById(
            @Param("id") long id,
            @Param("sku") String sku,
            @Param("name") String name,
            @Param("description") String description,
            @Param("price") BigDecimal price,
            @Param("stock") Integer stock);

    @Modifying
    @Query("DELETE FROM products WHERE id = :id")
    Mono<Integer> deleteProductById(@Param("id") long id);
}
