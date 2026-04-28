package com.codereview.auth.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.InputStream;

/**
 * Initializes the Firebase Admin SDK.
 *
 * SETUP: You need a firebase-service-account.json file.
 * Get it from: Firebase Console → Project Settings → Service Accounts → Generate new private key.
 * Place the file in: auth-service/src/main/resources/firebase-service-account.json
 * This file must NEVER be committed to git. Add it to .gitignore.
 *
 * The FirebaseAuth bean is then injected into the controller to verify ID tokens.
 */
@Slf4j
@Configuration
public class FirebaseConfig {

    @Value("${firebase.credentials-path}")
    private String credentialsPath;

    private final ResourceLoader resourceLoader;

    public FirebaseConfig(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Bean
    public FirebaseApp firebaseApp() throws IOException {
        // Prevent duplicate initialization if the bean is created multiple times
        if (!FirebaseApp.getApps().isEmpty()) {
            log.info("Firebase already initialized, reusing existing app.");
            return FirebaseApp.getInstance();
        }

        Resource resource = resourceLoader.getResource(credentialsPath);
        try (InputStream serviceAccount = resource.getInputStream()) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(serviceAccount))
                    .build();

            FirebaseApp app = FirebaseApp.initializeApp(options);
            log.info("Firebase Admin SDK initialized successfully.");
            return app;
        }
    }

    @Bean
    public FirebaseAuth firebaseAuth(FirebaseApp firebaseApp) {
        // FirebaseAuth is the main class we use to verify ID tokens
        return FirebaseAuth.getInstance(firebaseApp);
    }
}
