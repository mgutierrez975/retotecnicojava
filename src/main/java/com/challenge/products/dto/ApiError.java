package com.challenge.products.dto;

import com.challenge.products.model.ValidationIssue;
import java.time.Instant;
import java.util.List;

public record ApiError(Instant timestamp, int status, String code, String message, String path,
                       List<ValidationIssue> violations) {

    public ApiError {
        violations = List.copyOf(violations);
    }
}
