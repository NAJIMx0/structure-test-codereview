package com.codereview.webhook.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Resolves a GitHub login to a userId and GitHub access token.
 *
 * THE CRITICAL QUESTION: "How does the webhook service know which user owns the repo?"
 *
 * The webhook arrives with no user session, no JWT. It only contains:
 *   - The repository name: "octocat/my-project"
 *   - The repo owner's GitHub login: "octocat"
 *
 * Answer:
 * 1. We call the auth-service REST API: GET /api/users/github/{githubLogin}
 * 2. The auth-service looks up the user in MongoDB by githubLogin.
 * 3. We get back the userId (Firebase UID) and use it to load the user's stored GitHub token.
 *
 * This is an internal service-to-service call, so we use a plain RestClient
 * with the load balancer — the auth-service is resolved via Consul.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserResolverService {

    @Qualifier("loadBalancedRestClient")
    private final RestClient loadBalancedRestClient;

    @Value("${app.services.auth-service-name}")
    private String authServiceName;

    /**
     * Find the userId for a given GitHub login.
     * Calls: GET http://auth-service/api/users/github/{githubLogin}
     */
    public String resolveUserId(String githubLogin) {
        String url = "http://" + authServiceName + "/api/users/github/{login}";
        log.debug("Resolving userId for GitHub login: {}", githubLogin);

        UserResponse response = loadBalancedRestClient.get()
                .uri(url, githubLogin)
                .retrieve()
                .body(UserResponse.class);

        if (response == null || response.getId() == null) {
            throw new RuntimeException(
                    "Could not resolve user for GitHub login: " + githubLogin +
                    ". Make sure the user has connected their GitHub account.");
        }

        log.debug("Resolved GitHub login '{}' to userId '{}'", githubLogin, response.getId());
        return response.getId();
    }

    /**
     * Retrieve the decrypted GitHub access token for a user.
     *
     * In a real production system, you would:
     * 1. Call auth-service to get the encrypted token stored in MongoDB.
     * 2. Decrypt it in the webhook service using a shared encryption key.
     *
     * For simplicity here, the auth-service exposes a dedicated endpoint
     * that returns the decrypted token for internal service calls.
     * This endpoint is protected and should only be accessible within the cluster
     * (enforced via Kubernetes NetworkPolicy, not a public endpoint).
     */
    public String resolveGithubToken(String userId) {
        String url = "http://" + authServiceName + "/api/internal/users/{userId}/github-token";
        log.debug("Fetching GitHub token for userId: {}", userId);

        TokenResponse response = loadBalancedRestClient.get()
                .uri(url, userId)
                .retrieve()
                .body(TokenResponse.class);

        if (response == null || response.getToken() == null) {
            throw new RuntimeException(
                    "No GitHub token found for userId: " + userId +
                    ". User has not connected their GitHub account.");
        }

        return response.getToken();
    }

    // -------------------------------------------------------------------------
    // Internal DTOs for service-to-service calls
    // -------------------------------------------------------------------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class UserResponse {
        private String id;
        private String email;
        private String githubLogin;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TokenResponse {
        private String token;
    }
}
