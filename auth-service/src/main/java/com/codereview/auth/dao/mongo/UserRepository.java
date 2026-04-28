package com.codereview.auth.dao.mongo;

import com.codereview.auth.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * DAO layer for the users collection.
 *
 * MongoRepository<User, String>:
 *   - User  → document type
 *   - String → type of the @Id field (Firebase UID is a String)
 *
 * Spring Data generates all the query implementations at runtime —
 * you never write SQL or Mongo query strings for simple lookups.
 */
@Repository
public interface UserRepository extends MongoRepository<User, String> {

    /**
     * Find a user by their email address.
     * Used when a user logs in with email/password (Firebase password provider).
     */
    Optional<User> findByEmail(String email);

    /**
     * Find a user by their GitHub login name.
     * Used by the webhook service to resolve "who owns repository X?".
     * The webhook payload contains the repo owner's GitHub login, not a Firebase UID.
     */
    Optional<User> findByGithubLogin(String githubLogin);

    /**
     * Check if an email is already registered.
     * Used during registration to give a friendly error before Firebase creates the account.
     */
    boolean existsByEmail(String email);
}
