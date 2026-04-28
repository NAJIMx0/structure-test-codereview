package com.codereview.webhook.dao.mongo;

import com.codereview.webhook.model.Review;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * DAO for the reviews collection.
 * All method names follow Spring Data naming conventions —
 * Spring generates the queries automatically at startup.
 */
@Repository
public interface ReviewRepository extends MongoRepository<Review, String> {

    /** All reviews for a user — used on the main dashboard. */
    List<Review> findByUserIdOrderByCreatedAtDesc(String userId);

    /** All reviews for one repository — used on the repo detail page. */
    List<Review> findByRepositoryIdOrderByCreatedAtDesc(String repositoryId);

    /** All reviews for a specific commit — used to check if already processed. */
    List<Review> findByCommitSha(String commitSha);

    /** Check if a specific file in a specific commit was already reviewed. */
    boolean existsByCommitShaAndFilePath(String commitSha, String filePath);

    /** The history of scores for a repo — used by the line chart on the frontend. */
    List<Review> findByRepositoryIdOrderByCreatedAtAsc(String repositoryId);
}
