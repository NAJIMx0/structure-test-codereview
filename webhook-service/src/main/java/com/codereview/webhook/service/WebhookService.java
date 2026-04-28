package com.codereview.webhook.service;

import com.codereview.webhook.dto.request.GitHubPushPayload;
import com.codereview.webhook.dto.response.AnalysisResult;
import com.codereview.webhook.model.Review;

import java.util.List;

/**
 * Contract for the webhook processing pipeline.
 *
 * Separation of concerns:
 *   Controller → validates signature, calls processWebhook()
 *   Service    → orchestrates the full analysis pipeline
 *   DAO        → persists results, reads from cache
 *   Client     → calls external services (GitHub API, Python analyzer)
 */
public interface WebhookService {

    /**
     * Entry point for the GitHub push event processing pipeline.
     *
     * What this does (step by step):
     * 1. Extract the list of changed .py files from the payload.
     * 2. Resolve the repository owner to find their GitHub access token.
     * 3. For each Python file:
     *    a. Fetch file content from GitHub API.
     *    b. Compute SHA-256 hash of the content.
     *    c. Check Redis: if cached, return cached result.
     *    d. If not cached: call Python analyzer → store in Redis → store in MongoDB.
     *
     * @param payload The decoded GitHub push webhook payload.
     */
    void processWebhook(GitHubPushPayload payload);

    /**
     * Get all reviews for a user — called by the frontend dashboard.
     */
    List<Review> getReviewsForUser(String userId);

    /**
     * Get all reviews for one repository — called by the repo detail page.
     */
    List<Review> getReviewsForRepository(String repositoryId);

    /**
     * Get a single review by its MongoDB ID.
     */
    Review getReviewById(String reviewId);
}
