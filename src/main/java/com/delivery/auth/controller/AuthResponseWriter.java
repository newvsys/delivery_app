package com.delivery.auth.controller;

import com.delivery.auth.dto.AuthResponse;
import com.delivery.auth.service.AuthResult;
import com.delivery.auth.service.ClientContext;
import com.delivery.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Function;

/**
 * Builds token responses consistently for every endpoint that signs a user in:
 * WEB clients get the refresh token as an HttpOnly cookie, mobile clients in the body.
 */
@Component
@RequiredArgsConstructor
public class AuthResponseWriter {

    private static final String BEARER = "Bearer";

    private final RefreshTokenCookieFactory cookieFactory;

    public ResponseEntity<AuthResponse> write(HttpStatus status, AuthResult result, ClientContext client) {
        return write(status, result, client, Function.identity());
    }

    /** Same as {@link #write(HttpStatus, AuthResult, ClientContext)} but lets the caller extend the body. */
    public <T> ResponseEntity<T> write(HttpStatus status, AuthResult result, ClientContext client,
                                       Function<AuthResponse, T> bodyMapper) {
        Instant now = Instant.now();
        long accessTtl = Duration.between(now, result.accessToken().expiresAt()).toSeconds();
        boolean web = client.clientType().usesCookie();

        AuthResponse body = new AuthResponse(
                result.accessToken().value(),
                BEARER,
                accessTtl,
                web ? null : result.refreshToken().value(),
                web ? null : Duration.between(now, result.refreshToken().expiresAt()).toSeconds(),
                UserResponse.from(result.user()));

        ResponseEntity.BodyBuilder builder = ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache");
        if (web) {
            builder.header(HttpHeaders.SET_COOKIE,
                    cookieFactory.create(result.refreshToken().value(), result.refreshToken().expiresAt()).toString());
        }
        return builder.body(bodyMapper.apply(body));
    }

    /** 204 response that also clears the refresh-token cookie for WEB clients. */
    public ResponseEntity<Void> noContent(ClientContext client) {
        ResponseEntity.HeadersBuilder<?> builder = ResponseEntity.noContent();
        if (client.clientType().usesCookie()) {
            builder.header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString());
        }
        return builder.build();
    }
}

