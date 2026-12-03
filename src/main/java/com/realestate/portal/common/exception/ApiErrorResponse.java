package com.realestate.portal.common.exception;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        Map<String, String> validationErrors
) {
    public static ApiErrorResponse of(int status, String error, String code, String message, String path) {
        return new ApiErrorResponse(Instant.now(), status, error, code, message, path, null);
    }

    public static ApiErrorResponse withValidation(
            int status,
            String error,
            String code,
            String message,
            String path,
            Map<String, String> validationErrors
    ) {
        return new ApiErrorResponse(Instant.now(), status, error, code, message, path, validationErrors);
    }
}
