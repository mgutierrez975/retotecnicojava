package com.challenge.products.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Component
@Order(-2)
public class ApiErrorWebExceptionHandler implements WebExceptionHandler {

    private final ApiErrorFactory factory;
    private final ObjectMapper mapper;

    public ApiErrorWebExceptionHandler(ApiErrorFactory factory, ObjectMapper mapper) {
        this.factory = factory;
        this.mapper = mapper;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        return Mono.defer(() -> {
            var response = exchange.getResponse();
            if (response.isCommitted()) {
                return Mono.error(error);
            }
            var entity = factory.create(error, exchange.getRequest().getPath().value());
            return Mono.fromCallable(() -> mapper.writeValueAsBytes(entity.getBody()))
                    .flatMap(bytes -> {
                        response.setStatusCode(entity.getStatusCode());
                        response.getHeaders().putAll(entity.getHeaders());
                        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
                    });
        });
    }
}
