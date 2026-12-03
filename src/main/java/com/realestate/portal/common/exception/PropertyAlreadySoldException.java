package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class PropertyAlreadySoldException extends PortalException {

    public PropertyAlreadySoldException(String message) {
        super(HttpStatus.CONFLICT, "PROPERTY_ALREADY_SOLD", message);
    }
}
