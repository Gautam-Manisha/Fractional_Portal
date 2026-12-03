package com.realestate.portal.auth.dto;

import com.realestate.portal.user.dto.UserResponse;

/**
 * Authentication response payload containing a JWT token and safe user details.
 */
public class AuthResponse {

    private final String token;
    private final UserResponse user;

    public AuthResponse(String token, UserResponse user) {
        this.token = token;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public UserResponse getUser() {
        return user;
    }
}
