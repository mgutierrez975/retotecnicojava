package com.challenge.products.controller;

import com.challenge.products.dto.ProductInput;
import com.challenge.products.dto.ProductResponse;
import com.challenge.products.service.ProductService;
import java.net.URI;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping(value = "/api/v1/products", produces = MediaType.APPLICATION_JSON_VALUE)
public class ProductController {

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<ProductResponse>> create(@RequestBody Mono<ProductInput> input) {
        return input.map(ProductWebMapper::toDraft).flatMap(service::create)
                .map(ProductWebMapper::toResponse)
                .map(product -> ResponseEntity.created(URI.create("/api/v1/products/" + product.id())).body(product));
    }

    @GetMapping
    public Mono<List<ProductResponse>> findAll() {
        return service.findAll().map(ProductWebMapper::toResponse).collectList();
    }

    @GetMapping("/{id}")
    public Mono<ProductResponse> findById(@PathVariable String id) {
        return Mono.defer(() -> service.findById(ProductIdParser.parse(id)))
                .map(ProductWebMapper::toResponse);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ProductResponse> replace(@PathVariable String id, @RequestBody Mono<ProductInput> input) {
        return input.map(ProductWebMapper::toDraft)
                .flatMap(draft -> service.replace(ProductIdParser.parse(id), draft))
                .map(ProductWebMapper::toResponse);
    }

    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> delete(@PathVariable String id) {
        return Mono.defer(() -> service.delete(ProductIdParser.parse(id)))
                .thenReturn(ResponseEntity.noContent().build());
    }
}
