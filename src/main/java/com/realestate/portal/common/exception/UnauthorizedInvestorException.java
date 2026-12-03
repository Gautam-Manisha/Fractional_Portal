package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class UnauthorizedInvestorException extends PortalException {

    public UnauthorizedInvestorException(String message) {
        super(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED_INVESTOR", message);
    }

    public UnauthorizedInvestorException(HttpStatus status, String message) {
        super(status, status == HttpStatus.FORBIDDEN ? "FORBIDDEN_INVESTOR" : "UNAUTHORIZED_INVESTOR", message);
    }
}
