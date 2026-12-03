package com.realestate.portal.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when attempting to register with an email address that already exists.
 */
public class DuplicateEmailException extends ApiException {

    public DuplicateEmailException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
