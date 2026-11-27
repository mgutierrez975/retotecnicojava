package com.challenge.products.exception;

import com.challenge.products.dto.ApiError;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ServerWebExchange;

@RestControllerAdvice
public class ApiExceptionHandler {

    private final ApiErrorFactory factory;

    public ApiExceptionHandler(ApiErrorFactory factory) {
        this.factory = factory;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handle(Exception error, ServerWebExchange exchange) {
        return factory.create(error, exchange.getRequest().getPath().value());
    }
}
