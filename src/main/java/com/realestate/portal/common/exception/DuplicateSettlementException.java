package com.realestate.portal.common.exception;

import org.springframework.http.HttpStatus;

public class DuplicateSettlementException extends PortalException {

    public DuplicateSettlementException(String message) {
        super(HttpStatus.CONFLICT, "DUPLICATE_SETTLEMENT", message);
    }
}
