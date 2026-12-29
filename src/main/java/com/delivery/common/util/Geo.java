package com.delivery.common.util;

import java.math.BigDecimal;

/** Geographic helpers for "near me" searches. */
public final class Geo {

    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final double KM_PER_DEGREE_LATITUDE = 111.32;

    private Geo() {
    }

    /** Latitude / longitude rectangle that contains every point within the radius (cheap database pre-filter). */
    public record BoundingBox(BigDecimal minLatitude, BigDecimal maxLatitude,
                              BigDecimal minLongitude, BigDecimal maxLongitude) {

        public static BoundingBox around(double latitude, double longitude, double radiusKm) {
            double latDelta = radiusKm / KM_PER_DEGREE_LATITUDE;
            double lonDelta = radiusKm / (KM_PER_DEGREE_LATITUDE * Math.max(Math.cos(Math.toRadians(latitude)), 0.01));
            return new BoundingBox(BigDecimal.valueOf(latitude - latDelta), BigDecimal.valueOf(latitude + latDelta),
                    BigDecimal.valueOf(longitude - lonDelta), BigDecimal.valueOf(longitude + lonDelta));
        }
    }

    /** Great-circle (haversine) distance in km. */
    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    public static boolean isValidLocation(double latitude, double longitude) {
        return latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }
}

