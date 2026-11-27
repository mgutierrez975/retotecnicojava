package com.challenge.products.service;

import com.challenge.products.exception.DuplicateSkuException;
import com.challenge.products.exception.ProductNotFoundException;
import com.challenge.products.model.Product;
import com.challenge.products.model.ProductDraft;
import com.challenge.products.repository.ProductRepository;
import io.r2dbc.spi.R2dbcException;
import java.util.Locale;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ProductService {

    private final ProductRepository repository;
    private final ProductValidator validator;

    public ProductService(ProductRepository repository, ProductValidator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    public Mono<Product> create(ProductDraft draft) {
        return Mono.defer(() -> {
            validator.validate(draft);
            return repository.save(toProduct(null, draft))
                    .onErrorMap(this::isSkuConflict, DuplicateSkuException::new);
        });
    }

    public Flux<Product> findAll() {
        return Flux.defer(repository::findAllByOrderByIdAsc);
    }

    public Mono<Product> findById(long id) {
        return Mono.defer(() -> {
            validator.validateId(id);
            return repository.findById(id).switchIfEmpty(Mono.error(ProductNotFoundException::new));
        });
    }

    public Mono<Product> replace(long id, ProductDraft draft) {
        return Mono.defer(() -> {
            validator.validateId(id);
            validator.validate(draft);
            return repository.findById(id)
                    .switchIfEmpty(Mono.error(ProductNotFoundException::new))
                    .flatMap(existing -> repository.replaceById(id, draft.sku(), draft.name(), draft.description(),
                                    draft.price(), draft.stock())
                            .flatMap(rows -> rows == 0 ? Mono.error(new ProductNotFoundException())
                                    : Mono.just(toProduct(id, draft)))
                            .onErrorMap(this::isSkuConflict, DuplicateSkuException::new));
        });
    }

    public Mono<Void> delete(long id) {
        return Mono.defer(() -> {
            validator.validateId(id);
            return repository.deleteProductById(id)
                    .flatMap(rows -> rows == 0 ? Mono.error(new ProductNotFoundException()) : Mono.empty());
        });
    }

    private Product toProduct(Long id, ProductDraft draft) {
        return new Product(id, draft.sku(), draft.name(), draft.description(), draft.price(), draft.stock());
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
