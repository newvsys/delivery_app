package com.delivery.common.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Canonical forms for login identifiers so uniqueness checks and lookups are consistent.
 */
public final class IdentifierNormalizer {

    /** Country code added to national numbers entered without one. */
    public static final String DEFAULT_COUNTRY_CODE = "91";

    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");
    /** Indian mobile number without country code: 10 digits starting with 6-9. */
    private static final Pattern IN_MOBILE = Pattern.compile("^[6-9]\\d{9}$");

    private IdentifierNormalizer() {
    }

    /** Trims and lower-cases an email address. */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Normalizes a phone number to E.164 (e.g. {@code +919876543210}).
     * <p>
     * Strips spaces, dashes, dots and parentheses, then accepts Indian mobile numbers without
     * country code: {@code 9876543210}, {@code 09876543210} and {@code 919876543210} all become
     * {@code +919876543210}. Numbers already starting with {@code +} (or {@code 00}) are kept as
     * international numbers. Returns {@code null} for blank input. The result is not guaranteed to be
     * valid; use {@link #isValidPhone(String)}.
     */
    public static String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }
        String cleaned = phone.replaceAll("[\\s\\-().]", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.startsWith("00")) {
            return "+" + cleaned.substring(2);
        }
        if (cleaned.startsWith("+")) {
            return cleaned;
        }
        if (IN_MOBILE.matcher(cleaned).matches()) {
            return "+" + DEFAULT_COUNTRY_CODE + cleaned;
        }
        if (cleaned.startsWith("0") && IN_MOBILE.matcher(cleaned.substring(1)).matches()) {
            return "+" + DEFAULT_COUNTRY_CODE + cleaned.substring(1);
        }
        if (cleaned.startsWith(DEFAULT_COUNTRY_CODE)
                && IN_MOBILE.matcher(cleaned.substring(DEFAULT_COUNTRY_CODE.length())).matches()) {
            return "+" + cleaned;
        }
        return cleaned;
    }

    /** {@code true} if the number normalizes to a valid E.164 phone number. */
    public static boolean isValidPhone(String phone) {
        String normalized = normalizePhone(phone);
        return normalized != null && E164.matcher(normalized).matches();
    }

    public static boolean looksLikeEmail(String identifier) {
        return identifier != null && identifier.contains("@");
    }
}

