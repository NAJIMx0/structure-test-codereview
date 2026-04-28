package com.codereview.webhook.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableMongoAuditing
public class AppConfig {

    /**
     * Thread pool for @Async methods (processWebhook runs here).
     *
     * Configuration:
     *   corePoolSize  = 5   → Keep 5 threads alive even when idle
     *   maxPoolSize   = 20  → Scale up to 20 under heavy load
     *   queueCapacity = 100 → Queue up to 100 pending tasks before rejecting
     *
     * This means our webhook service can handle 20 concurrent push events
     * without blocking the HTTP threads that receive the webhooks.
     */
    @Bean(name = "webhookExecutor")
    public Executor webhookExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(5);
        executor.setMaxPoolSize(20);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("webhook-async-");
        executor.initialize();
        return executor;
    }
}
