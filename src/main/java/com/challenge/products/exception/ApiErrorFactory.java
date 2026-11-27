package com.challenge.products.exception;

import com.challenge.products.dto.ApiError;
import com.challenge.products.model.ValidationIssue;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ApiErrorFactory {

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiErrorFactory.class);
    private final Clock clock;

    public ApiErrorFactory(Clock clock) {
        this.clock = clock;
    }

    public ResponseEntity<ApiError> create(Throwable error, String path) {
        var status = 500;
        var code = "INTERNAL_ERROR";
        var message = "Ocurrió un error interno";
        List<ValidationIssue> violations = List.of();
        var headers = new HttpHeaders();

        if (error instanceof ProductValidationException validation) {
            status = 400;
            code = "VALIDATION_ERROR";
            message = validation.getMessage();
            violations = validation.getViolations();
        } else if (error instanceof ProductNotFoundException) {
            status = 404;
            code = "PRODUCT_NOT_FOUND";
            message = error.getMessage();
        } else if (error instanceof DuplicateSkuException) {
            status = 409;
            code = "SKU_ALREADY_EXISTS";
            message = error.getMessage();
        } else if (error instanceof OptimisticLockingFailureException) {
            status = 409;
            code = "PRODUCT_CONFLICT";
            message = "El producto cambió durante la operación; vuelve a consultarlo";
        } else if (error instanceof ResponseStatusException responseError) {
            status = responseError.getStatusCode().value();
            headers.putAll(responseError.getHeaders());
            code = switch (status) {
                case 400 -> "INVALID_REQUEST";
                case 405 -> "METHOD_NOT_ALLOWED";
                case 415 -> "UNSUPPORTED_MEDIA_TYPE";
                default -> status >= 500 ? "INTERNAL_ERROR" : "HTTP_ERROR";
            };
            message = switch (status) {
                case 400 -> "El cuerpo de la solicitud no es válido";
                case 405 -> "El método HTTP no está permitido";
                case 415 -> "El tipo de contenido debe ser application/json";
                default -> status >= 500 ? "Ocurrió un error interno" : "No se pudo procesar la solicitud HTTP";
            };
        }

        if (status >= 500) {
            LOGGER.error("Error inesperado al procesar {}", path, error);
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        var body = new ApiError(Instant.now(clock), status, code, message, path, violations);
        return ResponseEntity.status(status).headers(headers).body(body);
    }
}
