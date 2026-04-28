package com.codereview.webhook.dto.request;

import lombok.Builder;
import lombok.Data;

/**
 * What the webhook service sends to the Python analyzer service.
 * POST http://analyzer-service:5000/analyze
 *
 * Design note: we send the file CONTENT, not a path or URL.
 * This way the Python service is stateless — it doesn't need a GitHub token.
 * All GitHub API calls happen in the webhook service (Java), which already has the token.
 */
@Data
@Builder
public class AnalysisRequest {

    /** SHA-256 hash of the file content. Used for Redis cache key. */
    private String fileHash;

    /** Relative path from repo root. Example: "src/auth/login.py" */
    private String filePath;

    /** Full raw content of the Python file. */
    private String fileContent;

    /** The commit SHA that triggered this analysis. For traceability. */
    private String commitSha;

    /** Repository full name (owner/repo). For traceability. */
    private String repositoryFullName;
}
