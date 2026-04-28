package com.codereview.auth.security;

import com.codereview.auth.model.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Set;

/**
 * Generates and validates our internal JWTs.
 *
 * Key design decisions:
 * - We use HMAC-SHA256 (HS256) with a secret key loaded from config.
 * - The JWT carries: sub (userId), email, roles, provider.
 * - Other microservices can validate this token independently using the same secret
 *   — no network call needed to the auth service on every request.
 */
@Slf4j
@Component
public class JwtTokenProvider {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs) {

        // The secret must be at least 32 characters for HS256
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    /**
     * Generates a signed JWT for a given user.
     *
     * Claims embedded in the token:
     *  sub      → user ID (Firebase UID)
     *  email    → user's email
     *  roles    → Set<String> of role names
     *  provider → login provider (google.com / github.com)
     */
    public String generateToken(User user) {
        Date now    = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .subject(user.getId())
                .claim("email", user.getEmail())
                .claim("roles", user.getRoles())
                .claim("provider", user.getProvider())
                .claim("displayName", user.getDisplayName())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    /**
     * Validates a JWT and extracts its claims.
     * Returns null if the token is invalid or expired — the filter handles the rest.
     */
    public Claims validateAndExtractClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            log.warn("JWT expired: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.warn("JWT unsupported: {}", e.getMessage());
        } catch (MalformedJwtException e) {
            log.warn("JWT malformed: {}", e.getMessage());
        } catch (SecurityException e) {
            log.warn("JWT signature invalid: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.warn("JWT claims empty: {}", e.getMessage());
        }
        return null;
    }

    public String extractUserId(String token) {
        Claims claims = validateAndExtractClaims(token);
        return claims != null ? claims.getSubject() : null;
    }

    @SuppressWarnings("unchecked")
    public Set<String> extractRoles(String token) {
        Claims claims = validateAndExtractClaims(token);
        if (claims == null) return Set.of();
        Object roles = claims.get("roles");
        if (roles instanceof Set<?> set) return (Set<String>) set;
        return Set.of();
    }

    public boolean isValid(String token) {
        return validateAndExtractClaims(token) != null;
    }
}
