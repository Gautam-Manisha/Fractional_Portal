package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class InvalidInvestmentException extends PortalException {

    public InvalidInvestmentException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_INVESTMENT", message);
    }
}
