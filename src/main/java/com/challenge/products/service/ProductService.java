package com.challenge.products.service;

import com.challenge.products.exception.DuplicateSkuException;
import com.challenge.products.exception.ProductNotFoundException;
import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.repository.ProductRepository;
import io.r2dbc.spi.R2dbcException;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository repository;
    private final ProductValidator validator;

    public Mono<Product> create(ProductDraft draft) {
        return Mono.defer(() -> {
            validator.validate(draft);
            return repository.save(new Product(null, draft.sku(), draft.name(), draft.description(),
                            draft.price(), draft.stock(), draft.estado() == null || draft.estado()))
                    .onErrorMap(this::isSkuConflict, DuplicateSkuException::new);
        });
    }

    public Flux<Product> findAll() {
        return Flux.defer(repository::findAllByEstadoTrueOrderByIdAsc);
    }

    public Mono<Product> findById(long id) {
        return Mono.defer(() -> {
            validator.validateId(id);
            return repository.findByIdAndEstadoTrue(id).switchIfEmpty(Mono.error(ProductNotFoundException::new));
        });
    }

    public Mono<Product> replace(long id, ProductDraft draft) {
        return Mono.defer(() -> {
            validator.validateId(id);
            validator.validate(draft);
            return repository.findById(id)
                    .filter(product -> product.isEstado() || Boolean.TRUE.equals(draft.estado()))
                    .switchIfEmpty(Mono.error(ProductNotFoundException::new))
                    .flatMap(existing -> repository.save(existing.withDraft(draft)))
                    .onErrorMap(this::isSkuConflict, DuplicateSkuException::new);
        });
    }

    public Mono<Void> deactivate(long id) {
        return findById(id).flatMap(product -> repository.save(product.deactivate())).then();
    }

    private boolean isSkuConflict(Throwable error) {
        var cause = error;
        while (cause != null) {
            if (cause instanceof R2dbcException databaseError
                    && "23505".equals(databaseError.getSqlState())
                    && databaseError.getMessage() != null
                    && databaseError.getMessage().toUpperCase(Locale.ROOT).contains("UQ_PRODUCTS_SKU")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }
}
