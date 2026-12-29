package com.delivery.security;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;

import java.nio.charset.StandardCharsets;

/**
 * Server-side password checks that complement the bean-validation rules on request DTOs.
 */
public final class PasswordPolicy {

    /** BCrypt only uses the first 72 bytes of input; reject longer passwords rather than silently truncating. */
    public static final int MAX_BCRYPT_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            throw new ApiException(ErrorCode.INVALID_PASSWORD,
                    "Password must not exceed " + MAX_BCRYPT_BYTES + " bytes.");
        }
    }
}

