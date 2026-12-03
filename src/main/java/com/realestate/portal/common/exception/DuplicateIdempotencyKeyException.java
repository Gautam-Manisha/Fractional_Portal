package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class DuplicateIdempotencyKeyException extends PortalException {

    public DuplicateIdempotencyKeyException(String message) {
        super(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT", message);
    }
}
