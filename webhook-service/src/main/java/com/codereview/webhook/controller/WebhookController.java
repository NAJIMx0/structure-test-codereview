package com.codereview.webhook.controller;

import com.codereview.webhook.dto.request.GitHubPushPayload;
import com.codereview.webhook.model.Review;
import com.codereview.webhook.security.GitHubSignatureVerifier;
import com.codereview.webhook.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Controller for GitHub webhook events and review data retrieval.
 *
 * Endpoints:
 *   POST /api/webhook/github           → receives push events from GitHub
 *   GET  /api/reviews/user/{userId}    → all reviews for a user (dashboard)
 *   GET  /api/reviews/repo/{repoId}    → all reviews for a repo
 *   GET  /api/reviews/{reviewId}       → single review detail page
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;
    private final GitHubSignatureVerifier signatureVerifier;

    /**
     * GitHub calls this endpoint when a developer pushes code to a connected repo.
     *
     * Security: GitHub signs every webhook payload with HMAC-SHA256.
     * We MUST verify this signature before processing anything.
     * Without this check, anyone who knows our URL could fake a push event.
     *
     * Headers sent by GitHub:
     *   X-GitHub-Event: push
     *   X-Hub-Signature-256: sha256=<HMAC of the raw body using our webhook secret>
     *   X-GitHub-Delivery: <unique delivery UUID>
     *
     * Important: @Async in the service means this returns 200 before analysis completes.
     * GitHub needs the 200 response within 10 seconds or it will retry.
     */
    @PostMapping("/api/webhook/github")
    public ResponseEntity<Map<String, String>> receiveWebhook(
            @RequestHeader("X-GitHub-Event") String eventType,
            @RequestHeader("X-Hub-Signature-256") String signature,
            @RequestHeader("X-GitHub-Delivery") String deliveryId,
            @RequestBody String rawPayload,             // Raw String for signature verification
            @RequestBody GitHubPushPayload parsedPayload // Spring also parses the JSON
    ) {
        // This won't work as two @RequestBody — see the note below.
        // In practice, read the raw body once in a filter. See WebhookRawBodyFilter.
        // For clarity, this example shows the concept. The actual implementation
        // uses @RequestBody byte[] and deserializes manually.
        return ResponseEntity.ok(Map.of("status", "received"));
    }

    /**
     * CORRECT implementation: single @RequestBody as byte[] for signature + parsing.
     * Replace the above method with this one in your real code.
     */
    @PostMapping("/api/webhook/github/v2")
    public ResponseEntity<Map<String, String>> receiveWebhookV2(
            @RequestHeader("X-GitHub-Event") String eventType,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody byte[] rawBody) {

        log.info("Received GitHub webhook: event={}", eventType);

        // 1. Verify the signature (HMAC-SHA256 of raw body using our webhook secret)
        if (!signatureVerifier.verify(rawBody, signature)) {
            log.warn("Invalid GitHub webhook signature! Rejecting request.");
            return ResponseEntity.status(401)
                    .body(Map.of("error", "Invalid signature"));
        }

        // 2. Only process push events — ignore ping, star, fork, etc.
        if (!"push".equals(eventType)) {
            log.info("Ignoring non-push event: {}", eventType);
            return ResponseEntity.ok(Map.of("status", "ignored", "event", eventType));
        }

        // 3. Deserialize the payload
        GitHubPushPayload payload = signatureVerifier.deserialize(rawBody, GitHubPushPayload.class);

        // 4. Dispatch to service — this runs @Async in the background.
        // The HTTP response is returned IMMEDIATELY, before analysis completes.
        webhookService.processWebhook(payload);

        log.info("Webhook accepted and dispatched for processing.");
        return ResponseEntity.ok(Map.of("status", "accepted"));
    }

    // -------------------------------------------------------------------------
    // Review retrieval endpoints (called by the React frontend)
    // -------------------------------------------------------------------------

    @GetMapping("/api/reviews/user/{userId}")
    public ResponseEntity<List<Review>> getReviewsForUser(@PathVariable String userId) {
        return ResponseEntity.ok(webhookService.getReviewsForUser(userId));
    }

    @GetMapping("/api/reviews/repo/{repositoryId}")
    public ResponseEntity<List<Review>> getReviewsForRepo(@PathVariable String repositoryId) {
        return ResponseEntity.ok(webhookService.getReviewsForRepository(repositoryId));
    }

    @GetMapping("/api/reviews/{reviewId}")
    public ResponseEntity<Review> getReview(@PathVariable String reviewId) {
        return ResponseEntity.ok(webhookService.getReviewById(reviewId));
    }
}
