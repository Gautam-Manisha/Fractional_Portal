package com.realestate.portal.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when login credentials (email or password) are invalid.
 */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }
}
