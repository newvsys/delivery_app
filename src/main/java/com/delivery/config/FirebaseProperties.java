package com.delivery.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Firebase Cloud Messaging (push notifications) settings bound from {@code app.firebase.*}.
 *
 * @param enabled              master switch; when false no push is sent (device tokens are still stored)
 * @param serviceAccountFile   service-account JSON, e.g. {@code file:/run/secrets/firebase.json} or
 *                             {@code classpath:firebase-service-account.json}; never commit it
 * @param riderRequestRadiusKm online riders within this distance of the store / restaurant get "new delivery
 *                             request" pushes
 * @param maxRidersPerRequest  at most this many nearby riders are notified per order
 */
@ConfigurationProperties(prefix = "app.firebase")
public record FirebaseProperties(
        @DefaultValue("false") boolean enabled,
        String serviceAccountFile,
        @DefaultValue("5") double riderRequestRadiusKm,
        @DefaultValue("20") int maxRidersPerRequest) {
}

