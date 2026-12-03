package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class PayoutCalculationException extends PortalException {

    public PayoutCalculationException(String errorCode, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, errorCode, message);
    }
}
