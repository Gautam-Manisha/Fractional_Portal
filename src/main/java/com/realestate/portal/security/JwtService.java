package com.realestate.portal.security;

import com.realestate.portal.user.entity.Role;
import com.realestate.portal.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Generates and validates HS256 JWT tokens storing user email and role claims.
 */
@Service
public class JwtService {

    private static final int MIN_HS256_KEY_BYTES = 32;
    private static final String ROLE_CLAIM = "role";

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret:}") String secret,
            @Value("${app.jwt.expiration-ms:86400000}") long expirationMs) {
        this.signingKey = buildSigningKey(secret);
        this.expirationMs = expirationMs;
    }

    public String generateToken(User user) {
        return generateToken(user, expirationMs);
    }

    String generateToken(User user, long ttlMillis) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(user.getEmail())
                .claim(ROLE_CLAIM, user.getRole().name())
                .issuedAt(new Date(now))
                .expiration(new Date(now + ttlMillis))
                .signWith(signingKey)
                .compact();
    }

    public boolean isTokenValid(String token) {
        try {
            Claims claims = parseAndValidateClaims(token);
            return claims.getSubject() != null && claims.get(ROLE_CLAIM, String.class) != null;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public Claims parseAndValidateClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractEmail(String token) {
        return parseAndValidateClaims(token).getSubject();
    }

    public Role extractRole(String token) {
        String roleName = parseAndValidateClaims(token).get(ROLE_CLAIM, String.class);
        return Role.valueOf(roleName);
    }

    private SecretKey buildSigningKey(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET environment variable must be configured");
        }

        byte[] keyBytes = decodeSecretBytes(secret.trim());
        if (keyBytes.length < MIN_HS256_KEY_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 256 bits (32 bytes) for HS256"
            );
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private byte[] decodeSecretBytes(String secret) {
        try {
            byte[] decoded = Decoders.BASE64.decode(secret);
            if (decoded.length >= MIN_HS256_KEY_BYTES) {
                return decoded;
            }
        } catch (DecodingException | IllegalArgumentException ignored) {
            // Fall back to raw UTF-8 bytes when secret is not Base64-encoded.
        }
        return secret.getBytes(StandardCharsets.UTF_8);
    }
}
