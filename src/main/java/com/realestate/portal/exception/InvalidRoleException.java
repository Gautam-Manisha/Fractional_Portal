package com.realestate.portal.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a disallowed role is requested during registration.
 */
public class InvalidRoleException extends ApiException {

    public InvalidRoleException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
