package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class PropertyNotSaleableException extends PortalException {

    public PropertyNotSaleableException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "PROPERTY_NOT_SALEABLE", message);
    }
}
