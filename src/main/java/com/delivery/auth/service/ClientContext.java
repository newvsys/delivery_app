package com.delivery.auth.service;

import com.delivery.auth.model.ClientType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

/**
 * Information about the calling client/device captured for each issued refresh token.
 */
public record ClientContext(ClientType clientType, String deviceName, String ipAddress) {

    public static final String CLIENT_TYPE_HEADER = "X-Client-Type";
    public static final String DEVICE_NAME_HEADER = "X-Device-Name";
    private static final int MAX_DEVICE_NAME = 255;

    public static ClientContext from(HttpServletRequest request) {
        ClientType clientType = ClientType.parse(request.getHeader(CLIENT_TYPE_HEADER));
        String device = request.getHeader(DEVICE_NAME_HEADER);
        if (device == null || device.isBlank()) {
            device = request.getHeader(HttpHeaders.USER_AGENT);
        }
        return new ClientContext(clientType, truncate(device), request.getRemoteAddr());
    }

    private static String truncate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= MAX_DEVICE_NAME ? trimmed : trimmed.substring(0, MAX_DEVICE_NAME);
    }
}

