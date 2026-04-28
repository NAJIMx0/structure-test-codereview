package com.codereview.webhook.service.impl;

import com.codereview.webhook.client.AnalyzerClient;
import com.codereview.webhook.client.GitHubApiClient;
import com.codereview.webhook.dao.mongo.ReviewRepository;
import com.codereview.webhook.dao.redis.AnalysisCacheDao;
import com.codereview.webhook.dto.request.AnalysisRequest;
import com.codereview.webhook.dto.request.GitHubPushPayload;
import com.codereview.webhook.dto.response.AnalysisResult;
import com.codereview.webhook.model.Review;
import com.codereview.webhook.service.WebhookService;
import com.codereview.webhook.service.UserResolverService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookServiceImpl implements WebhookService {

    private final ReviewRepository reviewRepository;
    private final AnalysisCacheDao analysisCacheDao;
    private final AnalyzerClient analyzerClient;
    private final GitHubApiClient gitHubApiClient;
    private final UserResolverService userResolverService;

    /**
     * Main pipeline. Annotated @Async so the webhook controller can return HTTP 200
     * immediately to GitHub. GitHub will retry if it doesn't get a 200 within 10 seconds.
     * The actual analysis runs in a background thread.
     */
    @Async
    @Override
    public void processWebhook(GitHubPushPayload payload) {
        String repoFullName = payload.getRepository().getFullName();
        String commitSha    = payload.getAfter();
        String ownerLogin   = payload.getRepository().getOwner().getLogin();

        log.info("Processing push event: repo={} commit={}", repoFullName, commitSha);

        // Step 1: Collect all Python files that changed in this push
        List<String> changedPyFiles = collectChangedPythonFiles(payload);
        if (changedPyFiles.isEmpty()) {
            log.info("No Python files changed in push event. Skipping analysis.");
            return;
        }
        log.info("Found {} Python file(s) to analyze: {}", changedPyFiles.size(), changedPyFiles);

        // Step 2: Resolve the repo owner → get their GitHub access token
        // The webhook has no user session, so we call the auth-service to look up the user
        String userId = userResolverService.resolveUserId(ownerLogin);
        String githubToken = userResolverService.resolveGithubToken(userId);

        // Step 3: Process each file through the full pipeline
        String[] repoParts = repoFullName.split("/");
        String owner = repoParts[0];
        String repo  = repoParts[1];

        for (String filePath : changedPyFiles) {
            try {
                processFile(userId, owner, repo, filePath, commitSha, repoFullName, githubToken);
            } catch (Exception e) {
                // Don't let one failed file abort the entire push processing
                log.error("Failed to process file: {} in commit: {}", filePath, commitSha, e);
            }
        }

        log.info("Finished processing push event: repo={} commit={}", repoFullName, commitSha);
    }

    /**
     * Full pipeline for a single file:
     * Fetch → Hash → Check cache → Analyze → Store cache → Store DB
     */
    private void processFile(String userId, String owner, String repo,
                             String filePath, String commitSha,
                             String repoFullName, String githubToken) {

        log.debug("Processing file: {}", filePath);

        // Idempotency check: skip if this file+commit combo was already reviewed
        if (reviewRepository.existsByCommitShaAndFilePath(commitSha, filePath)) {
            log.info("Skipping already-reviewed file: {} in commit: {}", filePath, commitSha);
            return;
        }

        // 3a. Fetch file content from GitHub
        String fileContent = gitHubApiClient.fetchFileContent(
                owner, repo, filePath, commitSha, githubToken);

        // 3b. Compute SHA-256 hash of the file content for Redis cache lookup
        String contentHash = sha256(fileContent);

        // 3c. Check Redis cache
        Optional<AnalysisResult> cached = analysisCacheDao.findByContentHash(contentHash);
        AnalysisResult result;

        if (cached.isPresent()) {
            log.info("Using cached analysis result for file: {}", filePath);
            result = cached.get();
        } else {
            // 3d. Call Python analyzer
            AnalysisRequest request = AnalysisRequest.builder()
                    .fileHash(contentHash)
                    .filePath(filePath)
                    .fileContent(fileContent)
                    .commitSha(commitSha)
                    .repositoryFullName(repoFullName)
                    .build();

            result = analyzerClient.analyze(request);

            // Store in Redis so the next identical file is served from cache
            analysisCacheDao.save(contentHash, result);
        }

        // 3e. Persist the review result in MongoDB
        Review review = buildReview(userId, repoFullName, commitSha, filePath, result);
        reviewRepository.save(review);
        log.info("Review saved: file={} score={}", filePath, review.getScore());
    }

    @Override
    public List<Review> getReviewsForUser(String userId) {
        return reviewRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Override
    public List<Review> getReviewsForRepository(String repositoryId) {
        return reviewRepository.findByRepositoryIdOrderByCreatedAtDesc(repositoryId);
    }

    @Override
    public Review getReviewById(String reviewId) {
        return reviewRepository.findById(reviewId)
                .orElseThrow(() -> new RuntimeException("Review not found: " + reviewId));
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Collects all Python (.py) files that were added or modified in the push event.
     * Files that were only removed are excluded — no content to analyze.
     */
    private List<String> collectChangedPythonFiles(GitHubPushPayload payload) {
        if (payload.getCommits() == null) return List.of();

        return payload.getCommits().stream()
                .flatMap(commit -> {
                    List<String> files = new ArrayList<>();
                    if (commit.getAdded()    != null) files.addAll(commit.getAdded());
                    if (commit.getModified() != null) files.addAll(commit.getModified());
                    return files.stream();
                })
                .filter(path -> path.endsWith(".py"))
                .distinct()  // A file modified in multiple commits counts once
                .collect(Collectors.toList());
    }

    /**
     * Computes the SHA-256 hash of a string.
     * Used as the Redis cache key — two files with identical content share the same key.
     */
    private String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed by the Java spec — this can never happen
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    /**
     * Maps the AnalysisResult DTO (from Python service) to a Review document (for MongoDB).
     * This is the mapping layer — keeps the model and DTO decoupled.
     */
    private Review buildReview(String userId, String repoFullName,
                               String commitSha, String filePath,
                               AnalysisResult result) {
        List<Review.ComplexityEntry> complexity = result.getComplexity() == null
                ? List.of()
                : result.getComplexity().stream()
                    .map(c -> Review.ComplexityEntry.builder()
                            .functionName(c.getFunctionName())
                            .value(c.getValue())
                            .build())
                    .collect(Collectors.toList());

        List<Review.AiComment> aiComments = result.getAiComments() == null
                ? List.of()
                : result.getAiComments().stream()
                    .map(c -> Review.AiComment.builder()
                            .line(c.getLine())
                            .comment(c.getComment())
                            .build())
                    .collect(Collectors.toList());

        return Review.builder()
                .userId(userId)
                .repositoryFullName(repoFullName)
                .commitSha(commitSha)
                .filePath(filePath)
                .score(result.getScore())
                .complexity(complexity)
                .styleIssues(result.getStyleIssues())
                .duplicationPct(result.getDuplicationPct())
                .aiComments(aiComments)
                .build();
    }
}
