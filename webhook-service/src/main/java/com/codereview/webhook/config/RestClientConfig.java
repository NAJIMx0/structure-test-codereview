package com.codereview.webhook.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Configures two different RestClient instances:
 *
 * 1. loadBalancedRestClient  → for calls to OUR OWN microservices (auth-service, analyzer-service).
 *    Uses @LoadBalanced so Spring Cloud resolves "http://service-name/..." via Consul.
 *    If 3 replicas of analyzer-service are running, load balancer distributes requests evenly.
 *
 * 2. plainRestClient → for calls to EXTERNAL services (GitHub API, etc.).
 *    No load balancing — the URL is a real internet hostname.
 *
 * WHY TWO BEANS?
 * You cannot use a @LoadBalanced RestClient for external URLs because the load balancer
 * tries to resolve "github.com" as a Consul service name and fails.
 * The @Qualifier annotation on injection points selects the right one.
 */
@Configuration
public class RestClientConfig {

    /**
     * Load-balanced client for internal microservice calls.
     * Inject with: @Qualifier("loadBalancedRestClient")
     *
     * The @LoadBalanced annotation tells Spring Cloud to intercept requests
     * and use the service registry (Consul) to resolve service names to IPs.
     */
    @Bean
    @LoadBalanced
    public RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean("loadBalancedRestClient")
    public RestClient loadBalancedRestClient(
            @LoadBalanced RestClient.Builder builder) {
        return builder
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    /**
     * Plain client for external API calls (GitHub).
     * Inject with: @Qualifier("plainRestClient")
     */
    @Bean("plainRestClient")
    public RestClient plainRestClient() {
        return RestClient.builder()
                .defaultHeader("Content-Type", "application/json")
                .build();
    }
}
