package com.codereview.webhook.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/**
 * Represents the JSON body that GitHub sends to POST /api/webhook/github
 * when a developer pushes code to a connected repository.
 *
 * We only map the fields we actually need.
 * @JsonIgnoreProperties(ignoreUnknown = true) tells Jackson to silently ignore
 * the ~50 other fields GitHub sends (labels, timestamps, etc.).
 *
 * Full GitHub payload reference:
 * https://docs.github.com/en/webhooks/webhook-events-and-payloads#push
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GitHubPushPayload {

    /** The full git ref that was pushed. Examples: "refs/heads/main", "refs/heads/feature/login" */
    private String ref;

    /** SHA of the HEAD commit after the push. */
    private String after;

    /** SHA of the HEAD commit before the push. */
    private String before;

    /** The repository that was pushed to. */
    private Repository repository;

    /** The GitHub user who pushed the code. */
    private Pusher pusher;

    /** List of commits included in the push. */
    private List<Commit> commits;

    // -------------------------------------------------------------------------
    // Nested classes — each maps to a nested JSON object in the payload
    // -------------------------------------------------------------------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Repository {
        private Long id;

        @JsonProperty("full_name")
        private String fullName;           // "octocat/my-project"

        @JsonProperty("default_branch")
        private String defaultBranch;

        private Owner owner;

        @JsonProperty("clone_url")
        private String cloneUrl;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class Owner {
            private String login;          // GitHub username of the repo owner
            private String email;
        }
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Pusher {
        private String name;               // GitHub username
        private String email;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Commit {
        private String id;                 // Full commit SHA

        private String message;

        /** Files added in this commit. Relative paths from repo root. */
        private List<String> added;

        /** Files modified in this commit. */
        private List<String> modified;

        /** Files removed in this commit. */
        private List<String> removed;
    }
}
