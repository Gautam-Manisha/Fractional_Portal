package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidFinancialOperationException extends PortalException {

    public InvalidFinancialOperationException(String errorCode, String message) {
        super(HttpStatus.BAD_REQUEST, errorCode, message);
    }
}
