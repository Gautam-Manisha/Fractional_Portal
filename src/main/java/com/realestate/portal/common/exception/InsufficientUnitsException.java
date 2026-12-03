package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class InsufficientUnitsException extends PortalException {

    public InsufficientUnitsException(String message) {
        super(HttpStatus.CONFLICT, "INSUFFICIENT_UNITS", message);
    }
}
