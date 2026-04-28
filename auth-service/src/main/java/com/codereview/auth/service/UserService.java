package com.codereview.auth.service;

import com.codereview.auth.dto.response.AuthResponse;
import com.codereview.auth.dto.response.UserResponse;
import com.codereview.auth.model.User;
import com.google.firebase.auth.FirebaseToken;

import java.util.List;

/**
 * Contract for user management.
 * The controller depends on this interface, NOT on the implementation.
 * This lets us swap implementations (e.g., for tests) without touching the controller.
 */
public interface UserService {

    /**
     * Called after Firebase verifies the user's ID token.
     * Creates a new user record if this is their first login,
     * or updates existing fields (displayName, avatarUrl) if they already exist.
     *
     * This is the "upsert" pattern: INSERT if new, UPDATE if existing.
     *
     * @param firebaseToken the decoded, verified Firebase token
     * @return our internal JWT + user info
     */
    AuthResponse loginOrRegister(FirebaseToken firebaseToken);

    /**
     * Find a user by their internal ID (Firebase UID).
     * Called by other microservices via REST to resolve ownership.
     */
    UserResponse findById(String userId);

    /**
     * Find a user by their GitHub login name.
     * The webhook service calls this to resolve "owner of pushed repo".
     */
    UserResponse findByGithubLogin(String githubLogin);

    /**
     * Admin endpoint: list all users.
     */
    List<UserResponse> findAll();

    /**
     * Store the GitHub OAuth access token after the user connects GitHub.
     * The token should be encrypted before storage.
     */
    void saveGithubToken(String userId, String encryptedToken, String githubLogin);

    /**
     * Maps a User document to a safe UserResponse DTO.
     * Exposed on the interface so other services in this package can reuse it.
     */
    UserResponse toResponse(User user);
}
