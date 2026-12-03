package com.realestate.portal.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "test-only-jwt-secret-key-for-unit-and-context-tests-256-bits";

    private final JwtService jwtService = new JwtService(TEST_SECRET, 3_600_000L);

    @Test
    void generateAndValidateTokenExtractsEmailAndRole() {
        User user = new User("Alice", "alice@example.com", "hash", Role.INVESTOR);

        String token = jwtService.generateToken(user);

        assertNotNull(token);
        assertTrue(jwtService.isTokenValid(token));
        assertEquals("alice@example.com", jwtService.extractEmail(token));
        assertEquals(Role.INVESTOR, jwtService.extractRole(token));
    }

    @Test
    void expiredTokenIsRejected() {
        User user = new User("Alice", "alice@example.com", "hash", Role.BROKER);

        String expiredToken = jwtService.generateToken(user, -1_000L);

        assertFalse(jwtService.isTokenValid(expiredToken));
        assertThrows(ExpiredJwtException.class, () -> jwtService.parseAndValidateClaims(expiredToken));
    }

    @Test
    void tamperedOrWrongSignatureTokenIsRejected() {
        User user = new User("Alice", "alice@example.com", "hash", Role.ADMIN);
        String validToken = jwtService.generateToken(user);

        String tamperedToken = validToken.substring(0, validToken.length() - 4) + "abcd";
        JwtService otherService = new JwtService(
                "another-different-test-only-secret-key-at-least-256-bits-long",
                3_600_000L
        );

        assertFalse(jwtService.isTokenValid(tamperedToken));
        assertFalse(jwtService.isTokenValid("not.a.jwt"));
        assertFalse(otherService.isTokenValid(validToken));
        assertThrows(JwtException.class, () -> otherService.parseAndValidateClaims(validToken));
    }

    @Test
    void weakOrBlankSecretIsRejected() {
        assertThrows(IllegalStateException.class, () -> new JwtService("", 3_600_000L));
        assertThrows(IllegalStateException.class, () -> new JwtService("short-secret", 3_600_000L));
    }
}
