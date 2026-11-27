package com.challenge.products.repository;

import com.challenge.products.model.Product;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProductRepository extends ReactiveCrudRepository<Product, Long> {

    Flux<Product> findAllByEstadoTrueOrderByIdAsc();

    Mono<Product> findByIdAndEstadoTrue(long id);
}
