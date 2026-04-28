package com.codereview.webhook.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * MongoDB document that stores one code review result.
 *
 * One push event can modify multiple files → one Review document per file.
 * Each Review is linked to: user → repository → commit → file.
 *
 * Indexed fields:
 *   - userId: to fetch all reviews for a user's dashboard
 *   - repositoryId: to fetch reviews per repo
 *   - commitSha: to check if a commit was already processed
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "reviews")
public class Review {

    @Id
    private String id;

    @Indexed
    private String userId;           // Firebase UID of the repo owner

    @Indexed
    private String repositoryId;     // Our MongoDB ID of the repository document

    private String repositoryFullName; // "owner/repo" — for display

    @Indexed
    private String commitSha;        // Git commit hash

    private String filePath;         // "src/auth/login.py"

    private int score;               // 0-100

    private List<ComplexityEntry> complexity;
    private List<String> styleIssues;
    private double duplicationPct;
    private List<AiComment> aiComments;

    @CreatedDate
    private Instant createdAt;

    // -------------------------------------------------------------------------
    // Embedded value objects (stored inline in the document, no separate collection)
    // -------------------------------------------------------------------------

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ComplexityEntry {
        private String functionName;
        private int value;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiComment {
        private int line;
        private String comment;
    }
}
