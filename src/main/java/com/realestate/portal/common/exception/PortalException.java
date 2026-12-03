package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public abstract class PortalException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    protected PortalException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
