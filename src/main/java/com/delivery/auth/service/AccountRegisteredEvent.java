package com.delivery.auth.service;

import com.delivery.user.model.User;

/**
 * Published (synchronously, inside the registration transaction) after an account was created via
 * {@code POST /v1/auth/register}. Listeners may create role specific data, e.g. the customer profile.
 * If a listener fails, the whole registration is rolled back.
 */
public record AccountRegisteredEvent(User user) {
}

