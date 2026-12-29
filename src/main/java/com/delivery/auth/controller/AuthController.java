package com.delivery.auth.controller;
import com.delivery.auth.dto.AuthResponse;
import com.delivery.auth.dto.ForgotPasswordRequest;
import com.delivery.auth.dto.LoginRequest;
import com.delivery.auth.dto.OtpChallengeResponse;
import com.delivery.auth.dto.OtpLoginRequest;
import com.delivery.auth.dto.OtpLoginSendRequest;
import com.delivery.auth.dto.RefreshTokenRequest;
import com.delivery.auth.dto.RegisterRequest;
import com.delivery.auth.dto.ResetPasswordRequest;
import com.delivery.auth.service.AuthService;
import com.delivery.auth.service.ClientContext;
import com.delivery.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;
import java.util.UUID;
@RestController
@ClientHeaders
@RequestMapping("/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Registration, login, token refresh and logout")
public class AuthController {
    private final AuthService authService;
    private final RefreshTokenCookieFactory cookieFactory;
    private final AuthResponseWriter responseWriter;
    @Operation(summary = "Register a new customer account (minimal details) and sign in",
            description = "Creates the user and an empty customer profile (no terms acceptance, no address). "
                    + "Prefer POST /v1/customers/register, which also captures the customer profile, "
                    + "terms acceptance and a verified phone number.")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        return responseWriter.write(HttpStatus.CREATED, authService.register(request, client), client);
    }
    @Operation(summary = "Sign in with email or phone and password")
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                              HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        return responseWriter.write(HttpStatus.OK, authService.login(request, client), client);
    }
    @Operation(summary = "Login with OTP - step 1: send an OTP to the registered mobile number",
            description = "Returns a verificationId (OTP valid for 15 minutes). Resend with POST "
                    + "/v1/phone-verification/resend. Errors: ACCOUNT_NOT_REGISTERED, ACCOUNT_DISABLED, "
                    + "OTP_LIMIT_EXCEEDED, OTP_PROVIDER_ERROR.")
    @PostMapping("/login/otp/send")
    @ResponseStatus(HttpStatus.CREATED)
    public OtpChallengeResponse sendLoginOtp(@Valid @RequestBody OtpLoginSendRequest request) {
        return OtpChallengeResponse.from(authService.sendLoginOtp(request.phone()));
    }
    @Operation(summary = "Login with OTP - step 2: verify the OTP and sign in",
            description = "Same response as /login (access token; refresh token as cookie for WEB or in the body "
                    + "for IOS / ANDROID). The OTP is single use. Errors: INVALID_OTP, PHONE_VERIFICATION_EXPIRED, "
                    + "PHONE_VERIFICATION_NOT_FOUND, OTP_LIMIT_EXCEEDED, ACCOUNT_DISABLED.")
    @PostMapping("/login/otp/verify")
    public ResponseEntity<AuthResponse> loginWithOtp(@Valid @RequestBody OtpLoginRequest request,
                                                     HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        return responseWriter.write(HttpStatus.OK, authService.loginWithOtp(request, client), client);
    }
    @Operation(summary = "Forgot password - step 1: send an OTP to the account's mobile number",
            description = "identifier is the account's e-mail or mobile number; the OTP always goes to the "
                    + "registered mobile (returned masked). Errors: ACCOUNT_NOT_REGISTERED, ACCOUNT_HAS_NO_PHONE, "
                    + "ACCOUNT_DISABLED, OTP_LIMIT_EXCEEDED, OTP_PROVIDER_ERROR.")
    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.CREATED)
    public OtpChallengeResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return OtpChallengeResponse.from(authService.sendPasswordResetOtp(request.identifier()));
    }
    @Operation(summary = "Forgot password - step 2: verify the OTP and set a new password",
            description = "Unlocks the account and signs out all sessions on all devices; then sign in with the "
                    + "new password. Errors: INVALID_OTP, PHONE_VERIFICATION_EXPIRED, PHONE_VERIFICATION_NOT_FOUND, "
                    + "OTP_LIMIT_EXCEEDED, VALIDATION_FAILED, INVALID_PASSWORD.")
    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
    }
    @Operation(summary = "Exchange a refresh token for a new access + refresh token (rotation)")
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody(required = false) RefreshTokenRequest body,
                                                HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        String rawToken = resolveRefreshToken(client, body, http);
        return responseWriter.write(HttpStatus.OK, authService.refresh(rawToken, client), client);
    }
    @Operation(summary = "Sign out of the current session (revokes its refresh token)")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody(required = false) RefreshTokenRequest body,
                                       HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        authService.logout(resolveRefreshToken(client, body, http));
        return responseWriter.noContent(client);
    }
    @Operation(summary = "Sign out of all sessions on all devices",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        ClientContext client = ClientContext.from(http);
        authService.logoutAllSessions(UUID.fromString(jwt.getSubject()));
        return responseWriter.noContent(client);
    }
    private String resolveRefreshToken(ClientContext client, RefreshTokenRequest body, HttpServletRequest http) {
        if (client.clientType().usesCookie()) {
            Cookie cookie = WebUtils.getCookie(http, cookieFactory.cookieName());
            return cookie == null ? null : cookie.getValue();
        }
        return body == null ? null : body.refreshToken();
    }
}