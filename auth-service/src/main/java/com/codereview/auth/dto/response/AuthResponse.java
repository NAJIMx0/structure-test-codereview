package com.codereview.auth.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.Set;

/**
 * What our backend returns to the frontend after successful authentication.
 * The frontend stores the `accessToken` and sends it as:
 *   Authorization: Bearer <accessToken>
 * on every subsequent request to any of our microservices.
 */
@Data
@Builder
public class AuthResponse {

    /** Our own internal JWT — NOT the Firebase token. */
    private String accessToken;

    /** Always "Bearer" — tells the client how to attach the token. */
    @Builder.Default
    private String tokenType = "Bearer";

    /** How long until the token expires, in milliseconds. */
    private long expiresIn;

    // ---- User info (so the frontend can display the user's profile immediately) ----
    private String userId;          // Firebase UID
    private String email;
    private String displayName;
    private String avatarUrl;
    private Set<String> roles;
}
