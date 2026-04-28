package com.codereview.auth.controller;

import com.codereview.auth.dto.request.FirebaseLoginRequest;
import com.codereview.auth.dto.response.AuthResponse;
import com.codereview.auth.dto.response.UserResponse;
import com.codereview.auth.service.UserService;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for authentication and user management.
 *
 * Endpoints:
 *   POST /api/auth/firebase-login  → verify Firebase token, return internal JWT
 *   GET  /api/users/{id}           → get user by ID (called by other services)
 *   GET  /api/users/github/{login} → resolve GitHub login to user (called by webhook-service)
 *   GET  /api/users               → list all users (admin only)
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class AuthController {

    private final FirebaseAuth firebaseAuth;
    private final UserService userService;

    /**
     * The main authentication endpoint.
     *
     * Frontend calls this with the Firebase ID token after Google/GitHub sign-in.
     * We verify it, upsert the user in MongoDB, and return our internal JWT.
     *
     * Example curl:
     *   curl -X POST http://localhost:8081/api/auth/firebase-login \
     *        -H "Content-Type: application/json" \
     *        -d '{"firebaseIdToken": "eyJhb..."}'
     */
    @PostMapping("/api/auth/firebase-login")
    public ResponseEntity<AuthResponse> firebaseLogin(
            @Valid @RequestBody FirebaseLoginRequest request) {

        FirebaseToken decodedToken;
        try {
            // This call goes to Firebase servers to verify the token signature.
            // It returns decoded claims: uid, email, name, picture, provider, etc.
            decodedToken = firebaseAuth.verifyIdToken(request.getFirebaseIdToken());
        } catch (FirebaseAuthException e) {
            log.warn("Firebase token verification failed: {}", e.getMessage());
            return ResponseEntity.status(401).build();
        }

        AuthResponse response = userService.loginOrRegister(decodedToken);
        return ResponseEntity.ok(response);
    }

    /**
     * Get user by ID. Called internally by other microservices.
     * Example: the webhook-service calls this to get the user's GitHub token
     * after resolving which user owns the pushed repository.
     */
    @GetMapping("/api/users/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable String id) {
        return ResponseEntity.ok(userService.findById(id));
    }

    /**
     * Resolve GitHub login → user. Called by the webhook-service.
     *
     * When GitHub sends a webhook, the payload contains the repo owner's GitHub login.
     * The webhook service calls this endpoint to find which user in our DB owns that login.
     *
     * Example: GET /api/users/github/octocat
     */
    @GetMapping("/api/users/github/{githubLogin}")
    public ResponseEntity<UserResponse> getUserByGithubLogin(
            @PathVariable String githubLogin) {
        return ResponseEntity.ok(userService.findByGithubLogin(githubLogin));
    }

    /**
     * List all users. Admin only (enforced by SecurityConfig).
     */
    @GetMapping("/api/users")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(userService.findAll());
    }
}
