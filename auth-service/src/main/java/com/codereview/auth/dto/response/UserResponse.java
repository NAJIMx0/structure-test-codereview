package com.codereview.auth.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Set;

/**
 * Safe user representation returned to the frontend.
 * NEVER expose githubAccessToken or any sensitive field in a DTO.
 */
@Data
@Builder
public class UserResponse {
    private String id;
    private String email;
    private String displayName;
    private String avatarUrl;
    private String provider;
    private String githubLogin;
    private Set<String> roles;
    private boolean active;
    private Instant createdAt;
}
