package com.codereview.webhook.dao.redis;

import com.codereview.webhook.dto.response.AnalysisResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * Redis cache for analysis results.
 *
 * Cache key strategy:
 *   analysis:{SHA-256 of file content}
 *
 * Why hash the content and not use commitSha + filePath?
 * → Two different commits can have the same file content (e.g., only unrelated files changed).
 * → Hashing the content lets us skip the Python service even across different commits.
 * → This saves both time (<30s requirement) and API cost (AI calls are expensive).
 *
 * Cache duration: configured in application.yml (default: 1 hour).
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class AnalysisCacheDao {

    private static final String KEY_PREFIX = "analysis:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.cache.analysis-ttl-seconds:3600}")
    private long ttlSeconds;

    /**
     * Look up a cached analysis result by content hash.
     * Returns Optional.empty() if no cache entry exists.
     */
    public Optional<AnalysisResult> findByContentHash(String contentHash) {
        String key = KEY_PREFIX + contentHash;
        String json = redisTemplate.opsForValue().get(key);

        if (json == null) {
            log.debug("Cache MISS for key: {}", key);
            return Optional.empty();
        }

        log.debug("Cache HIT for key: {}", key);
        try {
            return Optional.of(objectMapper.readValue(json, AnalysisResult.class));
        } catch (JsonProcessingException e) {
            log.error("Failed to deserialize cached analysis result for key: {}", key, e);
            // If deserialization fails, treat as a cache miss — don't crash the request
            redisTemplate.delete(key);
            return Optional.empty();
        }
    }

    /**
     * Store an analysis result in Redis with a TTL.
     * If Redis is unavailable, we log and continue — the cache is optional, not critical.
     */
    public void save(String contentHash, AnalysisResult result) {
        String key = KEY_PREFIX + contentHash;
        try {
            String json = objectMapper.writeValueAsString(result);
            redisTemplate.opsForValue().set(key, json, Duration.ofSeconds(ttlSeconds));
            log.debug("Cached analysis result for key: {} (TTL={}s)", key, ttlSeconds);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize analysis result for caching. Key: {}", key, e);
        } catch (Exception e) {
            // Redis is down? Log and move on — the system still works, just slower.
            log.warn("Redis unavailable, skipping cache write for key: {}", key, e);
        }
    }

    /** Explicitly evict a cache entry (e.g., if a user requests a fresh analysis). */
    public void evict(String contentHash) {
        redisTemplate.delete(KEY_PREFIX + contentHash);
        log.debug("Evicted cache entry for hash: {}", contentHash);
    }
}
