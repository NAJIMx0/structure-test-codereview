package com.codereview.webhook.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * HTTP client for the GitHub Contents API.
 *
 * After receiving a webhook, we know WHICH files changed (from the payload),
 * but we don't have the actual FILE CONTENT. We must fetch it via the GitHub API.
 *
 * Endpoint used:
 *   GET https://api.github.com/repos/{owner}/{repo}/contents/{path}?ref={commitSha}
 *
 * This client uses a NON-load-balanced RestClient because it calls github.com (external).
 * The @Qualifier("plainRestClient") distinguishes it from the @LoadBalanced one.
 */
@Slf4j
@Component
public class GitHubApiClient {

    private static final String GITHUB_API_BASE = "https://api.github.com";

    private final RestClient restClient;

    public GitHubApiClient(@Qualifier("plainRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * Fetch the raw content of a file at a specific commit.
     *
     * @param owner      GitHub username or org (from webhook payload)
     * @param repo       Repository name
     * @param filePath   Path to the file within the repo (e.g., "src/auth/login.py")
     * @param commitSha  The specific commit SHA to fetch at (for determinism)
     * @param githubToken The user's OAuth access token (decrypted before calling this)
     * @return Raw file content as a String
     */
    public String fetchFileContent(String owner, String repo,
                                   String filePath, String commitSha,
                                   String githubToken) {

        String url = GITHUB_API_BASE + "/repos/{owner}/{repo}/contents/{path}";

        log.debug("Fetching file from GitHub: {}/{}/{} at {}", owner, repo, filePath, commitSha);

        GitHubFileResponse response = restClient.get()
                .uri(url + "?ref={ref}", owner, repo, filePath, commitSha)
                .header("Authorization", "Bearer " + githubToken)
                .header("Accept", "application/vnd.github.v3+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .retrieve()
                .body(GitHubFileResponse.class);

        if (response == null || response.getContent() == null) {
            throw new RuntimeException("Empty response from GitHub API for: " + filePath);
        }

        // GitHub returns file content as Base64-encoded string with newlines.
        // We strip newlines before decoding.
        String base64Content = response.getContent().replace("\n", "").replace("\r", "");
        byte[] decoded = Base64.getDecoder().decode(base64Content);
        return new String(decoded, StandardCharsets.UTF_8);
    }

    // -------------------------------------------------------------------------
    // Response DTO for the GitHub Contents API
    // -------------------------------------------------------------------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GitHubFileResponse {
        private String name;
        private String path;
        private String sha;             // Git blob SHA (not the commit SHA)
        private long size;
        private String content;         // Base64-encoded file content
        private String encoding;        // Always "base64"

        @JsonProperty("download_url")
        private String downloadUrl;
    }
}
