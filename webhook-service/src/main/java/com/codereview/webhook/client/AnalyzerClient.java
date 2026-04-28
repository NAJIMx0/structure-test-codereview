package com.codereview.webhook.client;

import com.codereview.webhook.dto.request.AnalysisRequest;
import com.codereview.webhook.dto.response.AnalysisResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * HTTP client that calls the Python FastAPI analyzer service.
 *
 * Key design: uses a @LoadBalanced RestClient.
 * This means the URL "http://analyzer-service/analyze" is NOT a real hostname.
 * Spring Cloud LoadBalancer intercepts the call, asks Consul for the list of
 * running instances of "analyzer-service", and picks one (round-robin by default).
 *
 * Result: if we run 3 replicas of the Python service in Kubernetes,
 * Spring automatically distributes requests across all 3. No code change needed.
 */
@Slf4j
@Component
public class AnalyzerClient {

    private final RestClient restClient;
    private final String analyzerServiceName;

    public AnalyzerClient(
            @Qualifier("loadBalancedRestClient") RestClient restClient,
            @Value("${app.services.analyzer-service-name}") String analyzerServiceName) {
        this.restClient = restClient;
        this.analyzerServiceName = analyzerServiceName;
    }

    /**
     * Send a file to the Python analyzer and get the analysis result back.
     *
     * URL: http://{analyzerServiceName}/analyze
     * The load balancer resolves {analyzerServiceName} to a real IP:port via Consul.
     *
     * @throws AnalyzerUnavailableException if the call fails (network error, 5xx, timeout)
     */
    public AnalysisResult analyze(AnalysisRequest request) {
        String url = "http://" + analyzerServiceName + "/analyze";
        log.info("Calling analyzer service: {} for file: {}", url, request.getFilePath());

        try {
            AnalysisResult result = restClient.post()
                    .uri(url)
                    .body(request)
                    .retrieve()
                    .body(AnalysisResult.class);

            if (result == null) {
                throw new AnalyzerUnavailableException(
                        "Analyzer returned empty response for file: " + request.getFilePath());
            }

            log.info("Analysis complete for file: {} — score: {}", request.getFilePath(), result.getScore());
            return result;

        } catch (RestClientException e) {
            log.error("Failed to call analyzer service for file: {}", request.getFilePath(), e);
            throw new AnalyzerUnavailableException(
                    "Analyzer service call failed: " + e.getMessage(), e);
        }
    }

    /**
     * Specific exception for analyzer failures.
     * We don't let RestClientException bubble up — callers should handle OUR exception,
     * not Spring's internal exception.
     */
    public static class AnalyzerUnavailableException extends RuntimeException {
        public AnalyzerUnavailableException(String message) { super(message); }
        public AnalyzerUnavailableException(String message, Throwable cause) { super(message, cause); }
    }
}
