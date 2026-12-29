package com.delivery.auth.service;

import com.delivery.security.IssuedAccessToken;
import com.delivery.user.model.User;

/** Result of a successful register / login / refresh. */
public record AuthResult(User user, IssuedAccessToken accessToken, IssuedRefreshToken refreshToken) {
}

