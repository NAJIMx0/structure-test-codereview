package com.codereview.auth.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Set;

/**
 * MongoDB document that stores every user who has logged in via Firebase.
 *
 * Why MongoDB and not PostgreSQL here?
 * - User profiles can have flexible fields depending on login provider.
 * - MongoDB lets us add fields (githubLogin, avatarUrl, etc.) without migrations.
 *
 * The _id is the Firebase UID — this is intentional.
 * Firebase is the source of truth for identity; we are the source of truth for
 * application-level data (connected repos, reviews, settings).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "users")
public class User {

    /**
     * We use the Firebase UID as our primary key.
     * This lets us look up a user by UID in O(1) without a secondary index.
     * When the webhook service asks "who owns this repo?", it queries by this ID.
     */
    @Id
    private String id;                      // Firebase UID (e.g. "abc123xyz")

    @Indexed(unique = true)
    private String email;

    private String displayName;
    private String avatarUrl;

    /** Which provider they used: "google.com" | "github.com" | "password" */
    private String provider;

    /**
     * GitHub-specific fields — only populated when provider == "github.com"
     * or when the user connects GitHub separately via OAuth.
     */
    private String githubLogin;             // GitHub username (e.g. "octocat")
    private String githubAccessToken;       // Encrypted! Never store raw tokens.

    /**
     * Application roles. Using Set<String> instead of an enum keeps it flexible.
     * Possible values: "ROLE_DEVELOPER", "ROLE_ADMIN"
     */
    @Builder.Default
    private Set<String> roles = Set.of("ROLE_DEVELOPER");

    private boolean active;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
