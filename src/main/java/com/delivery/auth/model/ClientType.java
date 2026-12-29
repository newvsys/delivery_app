package com.delivery.auth.model;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;

import java.util.Locale;

/**
 * The calling client, sent in the {@code X-Client-Type} header.
 * Determines how the refresh token is delivered (HttpOnly cookie for WEB, response body for mobile).
 */
public enum ClientType {
    WEB,
    IOS,
    ANDROID;

    public static ClientType parse(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_CLIENT_TYPE);
        }
        try {
            return ClientType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.INVALID_CLIENT_TYPE);
        }
    }

    public boolean usesCookie() {
        return this == WEB;
    }
}

