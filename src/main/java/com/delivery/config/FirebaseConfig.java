package com.delivery.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * Initializes the Firebase Admin SDK so {@code FirebaseMessaging} can send push notifications. Best effort: when
 * disabled or the service-account file is missing / invalid the application still starts and pushes are skipped.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class FirebaseConfig {

    private final FirebaseProperties properties;

    @PostConstruct
    void initialize() {
        if (!properties.enabled()) {
            log.info("Firebase push notifications disabled (app.firebase.enabled=false)");
            return;
        }
        if (!FirebaseApp.getApps().isEmpty()) {
            return;
        }
        String location = properties.serviceAccountFile();
        if (location == null || location.isBlank()) {
            log.warn("Firebase enabled but app.firebase.service-account-file is not set; push notifications disabled");
            return;
        }
        Resource resource = new DefaultResourceLoader().getResource(location);
        if (!resource.exists()) {
            log.warn("Firebase service-account file not found at '{}'; push notifications disabled", location);
            return;
        }
        try (InputStream in = resource.getInputStream()) {
            FirebaseApp.initializeApp(FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(in))
                    .build());
            log.info("Firebase initialized; push notifications enabled");
        } catch (IOException | RuntimeException ex) {
            log.error("Firebase initialization failed; push notifications disabled: {}", ex.getMessage());
        }
    }
}

