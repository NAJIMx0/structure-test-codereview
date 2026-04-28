package com.codereview.webhook.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/**
 * The JSON response from POST http://analyzer-service:5000/analyze
 *
 * This matches exactly the JSON contract defined in the spec:
 * {
 *   "score": 78,
 *   "complexity": [ { "function": "login_user", "value": 12 } ],
 *   "style_issues": [ "Line 24: missing whitespace" ],
 *   "duplication_pct": 18,
 *   "ai_comments": [ { "line": 24, "comment": "This function does too much." } ]
 * }
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AnalysisResult {

    /** Overall quality score from 0 to 100. */
    private int score;

    /** Cyclomatic complexity per function. */
    private List<ComplexityEntry> complexity;

    /** List of PEP-8 style violations. */
    @JsonProperty("style_issues")
    private List<String> styleIssues;

    /** Percentage of duplicated code blocks (0.0 to 100.0). */
    @JsonProperty("duplication_pct")
    private double duplicationPct;

    /** AI-generated review comments with line numbers. */
    @JsonProperty("ai_comments")
    private List<AiComment> aiComments;

    // -------------------------------------------------------------------------
    // Nested types
    // -------------------------------------------------------------------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ComplexityEntry {
        @JsonProperty("function")
        private String functionName;
        private int value;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AiComment {
        private int line;
        private String comment;
    }
}
