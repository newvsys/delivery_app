package com.delivery.notification.dto;

/**
 * @param enabled  app.firebase.enabled
 * @param ready    Firebase initialized (service-account loaded)
 */
public record PushSettingsResponse(boolean enabled, boolean ready, double riderRequestRadiusKm,
                                   int maxRidersPerRequest) {
}

