package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class PropertyNotInvestableException extends PortalException {

    public PropertyNotInvestableException(String message) {
        super(HttpStatus.CONFLICT, "PROPERTY_NOT_INVESTABLE", message);
    }
}
