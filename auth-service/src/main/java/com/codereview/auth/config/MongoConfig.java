package com.codereview.auth.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Enables @CreatedDate and @LastModifiedDate annotations on MongoDB documents.
 * Without this, those fields remain null even if annotated.
 */
@Configuration
@EnableMongoAuditing
public class MongoConfig {
}
