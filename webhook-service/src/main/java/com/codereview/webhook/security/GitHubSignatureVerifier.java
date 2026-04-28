package com.codereview.webhook.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Verifies GitHub's HMAC-SHA256 webhook signature.
 *
 * GitHub signs every webhook payload with:
 *   HMAC-SHA256(rawBody, webhookSecret)
 * and sends it in the X-Hub-Signature-256 header as "sha256=<hex>".
 *
 * We compute the same HMAC on our side and compare.
 * We use MessageDigest.isEqual() for constant-time comparison to prevent timing attacks.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GitHubSignatureVerifier {

    @Value("${app.github.webhook-secret}")
    private String webhookSecret;

    private final ObjectMapper objectMapper;

    public boolean verify(byte[] rawBody, String signatureHeader) {
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            log.warn("Missing or malformed X-Hub-Signature-256 header");
            return false;
        }

        String receivedHex = signatureHeader.substring("sha256=".length());

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(
                    webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] computedHash = mac.doFinal(rawBody);
            String computedHex  = HexFormat.of().formatHex(computedHash);

            // Constant-time comparison prevents timing attacks
            return MessageDigest_isEqual(computedHex, receivedHex);

        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("Failed to compute HMAC-SHA256", e);
            return false;
        }
    }

    /**
     * Deserializes the raw body bytes into a Java object.
     * Convenience method so callers don't need to import ObjectMapper.
     */
    public <T> T deserialize(byte[] rawBody, Class<T> type) {
        try {
            return objectMapper.readValue(rawBody, type);
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize webhook payload", e);
        }
    }

    /**
     * Constant-time string comparison.
     * Regular string.equals() short-circuits on the first differing character,
     * which could theoretically leak timing information.
     */
    private boolean MessageDigest_isEqual(String a, String b) {
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) {
            result |= a.charAt(i) ^ b.charAt(i);
        }
        return result == 0;
    }
}
