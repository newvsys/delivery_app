package com.delivery.auth.model;

public enum RevokeReason {
    ROTATED,
    REUSE_DETECTED,
    LOGOUT,
    LOGOUT_ALL,
    EXPIRED,
    ACCOUNT_DISABLED,
    ROLE_CHANGED,
    /** All sessions are signed out after a password reset ("forgot password"). */
    PASSWORD_RESET
}

