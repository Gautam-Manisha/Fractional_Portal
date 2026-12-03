package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class InsufficientBalanceException extends PortalException {

    public InsufficientBalanceException(String message) {
        super(HttpStatus.valueOf(422), "INSUFFICIENT_BALANCE", message);
    }
}
