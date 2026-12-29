package com.delivery.auth.service;

import com.delivery.auth.dto.LoginRequest;
import com.delivery.auth.dto.OtpLoginRequest;
import com.delivery.auth.dto.RegisterRequest;
import com.delivery.auth.dto.ResetPasswordRequest;
import com.delivery.auth.model.RevokeReason;
import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.AppSecurityProperties;
import com.delivery.security.IssuedAccessToken;
import com.delivery.security.JwtService;
import com.delivery.security.PasswordPolicy;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.user.model.UserStatus;
import com.delivery.user.repository.UserRepository;
import com.delivery.verification.model.PhoneVerification;
import com.delivery.verification.model.PhoneVerificationPurpose;
import com.delivery.verification.service.PhoneVerificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static com.delivery.common.util.IdentifierNormalizer.looksLikeEmail;
import static com.delivery.common.util.IdentifierNormalizer.normalizeEmail;
import static com.delivery.common.util.IdentifierNormalizer.normalizePhone;

@Slf4j
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AppSecurityProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final PhoneVerificationService phoneVerificationService;

    /** Used to keep login timing identical whether or not the account exists (prevents user enumeration). */
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RefreshTokenService refreshTokenService,
                       AppSecurityProperties properties,
                       ApplicationEventPublisher eventPublisher,
                       PhoneVerificationService phoneVerificationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.phoneVerificationService = phoneVerificationService;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Self-registration. Always creates a {@link Role#CUSTOMER}; privileged roles are granted by an admin.
     * Role specific records (e.g. the customer profile) are created by {@link AccountRegisteredEvent}
     * listeners in the same transaction.
     */
    @Transactional
    public AuthResult register(RegisterRequest request, ClientContext client) {
        User user = createAccount(
                new NewAccount(request.fullName(), request.email(), request.phone(), request.password()),
                Role.CUSTOMER);
        eventPublisher.publishEvent(new AccountRegisteredEvent(user));
        log.info("User registered: userId={} clientType={}", user.getId(), client.clientType());
        return signIn(user, client);
    }

    /**
     * Creates an active account after validating the password policy and email/phone uniqueness.
     * Must run inside the caller's transaction so that any follow-up work (e.g. creating a
     * customer profile) is rolled back together with the account.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public User createAccount(NewAccount account, Role role) {
        String email = normalizeEmail(account.email());
        String phone = normalizePhone(account.phone());
        PasswordPolicy.validate(account.password());

        if (userRepository.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED);
        }
        if (phone != null && userRepository.existsByPhone(phone)) {
            throw new ApiException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }

        User user = new User();
        user.setFullName(account.fullName().trim());
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(account.password()));
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);

        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            // Concurrent registration with the same email/phone slipped past the exists-checks
            throw new ApiException(ErrorCode.ACCOUNT_ALREADY_EXISTS);
        }
    }

    /** Issues an access token and starts a new refresh-token session for the user. */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuthResult signIn(User user, ClientContext client) {
        IssuedAccessToken accessToken = jwtService.issueAccessToken(user);
        IssuedRefreshToken refreshToken = refreshTokenService.createForNewSession(user, client);
        return new AuthResult(user, accessToken, refreshToken);
    }

    /**
     * Email-or-phone + password login with brute-force lockout.
     * {@code noRollbackFor} keeps the failed-attempt counter even though an exception is thrown.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult login(LoginRequest request, ClientContext client) {
        Optional<User> found = findByIdentifier(request.identifier());

        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }

        User user = found.get();
        Instant now = Instant.now();

        if (user.isLocked(now)) {
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED);
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            recordFailedAttempt(user, now);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!user.isActive()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }

        userRepository.recordSuccessfulLogin(user.getId(), now);
        log.info("User logged in: userId={} clientType={}", user.getId(), client.clientType());
        return issueTokens(user, client);
    }

    // ------------------------------------------------------------------
    // Login with OTP
    // ------------------------------------------------------------------

    /**
     * Step 1 of "login with OTP": sends an OTP to a registered mobile number.
     * Not transactional: the slow MSG91 call must not hold a DB connection.
     */
    public PhoneVerification sendLoginOtp(String rawPhone) {
        String phone = normalizePhone(rawPhone);
        User user = (phone == null ? Optional.<User>empty() : userRepository.findByPhone(phone))
                .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_NOT_REGISTERED));
        if (!user.isActive()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        return phoneVerificationService.sendForAccount(phone, PhoneVerificationPurpose.LOGIN);
    }

    /**
     * Step 2 of "login with OTP": checks the OTP (single use) and signs in. Also clears a password lockout,
     * since the user has proven ownership of the account's mobile number.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult loginWithOtp(OtpLoginRequest request, ClientContext client) {
        PhoneVerification verification = phoneVerificationService.verifyAndConsume(
                request.verificationId(), request.otp(), PhoneVerificationPurpose.LOGIN);
        User user = userRepository.findByPhone(verification.getPhone())
                .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_NOT_REGISTERED));
        if (!user.isActive()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        userRepository.recordSuccessfulLogin(user.getId(), Instant.now());
        log.info("User logged in with OTP: userId={} clientType={}", user.getId(), client.clientType());
        return issueTokens(user, client);
    }

    // ------------------------------------------------------------------
    // Forgot password (OTP to the account's mobile number)
    // ------------------------------------------------------------------

    /**
     * Step 1 of "forgot password": sends an OTP to the mobile number of the account identified by e-mail or phone.
     * Not transactional: the slow MSG91 call must not hold a DB connection.
     */
    public PhoneVerification sendPasswordResetOtp(String identifier) {
        User user = findByIdentifier(identifier)
                .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_NOT_REGISTERED));
        if (!user.isActive()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (user.getPhone() == null || user.getPhone().isBlank()) {
            throw new ApiException(ErrorCode.ACCOUNT_HAS_NO_PHONE);
        }
        return phoneVerificationService.sendForAccount(user.getPhone(), PhoneVerificationPurpose.PASSWORD_RESET);
    }

    /**
     * Step 2 of "forgot password": checks the OTP (single use), sets the new password, unlocks the account and
     * signs out every existing session.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public void resetPassword(ResetPasswordRequest request) {
        PhoneVerification verification = phoneVerificationService.verifyAndConsume(
                request.verificationId(), request.otp(), PhoneVerificationPurpose.PASSWORD_RESET);
        User user = userRepository.findByPhone(verification.getPhone())
                .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_NOT_REGISTERED));
        if (!user.isActive()) {
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        PasswordPolicy.validate(request.newPassword());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        int revoked = refreshTokenService.revokeAllForUser(user.getId(), RevokeReason.PASSWORD_RESET);
        log.info("Password reset with OTP: userId={} revokedSessions={}", user.getId(), revoked);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult refresh(String rawRefreshToken, ClientContext client) {
        RefreshTokenService.RotationResult rotation = refreshTokenService.rotate(rawRefreshToken, client);
        IssuedAccessToken accessToken = jwtService.issueAccessToken(rotation.user());
        return new AuthResult(rotation.user(), accessToken, rotation.refreshToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeSession(rawRefreshToken);
    }

    @Transactional
    public void logoutAllSessions(UUID userId) {
        int revoked = refreshTokenService.revokeAllForUser(userId, RevokeReason.LOGOUT_ALL);
        log.info("Logged out of all sessions: userId={} revokedTokens={}", userId, revoked);
    }

    private Optional<User> findByIdentifier(String identifier) {
        if (looksLikeEmail(identifier)) {
            return userRepository.findByEmail(normalizeEmail(identifier));
        }
        String phone = normalizePhone(identifier);
        return phone == null ? Optional.empty() : userRepository.findByPhone(phone);
    }

    private void recordFailedAttempt(User user, Instant now) {
        AppSecurityProperties.Login login = properties.login();
        userRepository.incrementFailedAttempts(user.getId());
        int locked = userRepository.lockIfThresholdReached(user.getId(), login.maxFailedAttempts(),
                now.plus(login.lockDuration()));
        if (locked > 0) {
            log.warn("Account locked after {} failed login attempts: userId={}", login.maxFailedAttempts(), user.getId());
        }
    }

    private AuthResult issueTokens(User user, ClientContext client) {
        IssuedAccessToken accessToken = jwtService.issueAccessToken(user);
        IssuedRefreshToken refreshToken = refreshTokenService.createForNewSession(user, client);
        return new AuthResult(user, accessToken, refreshToken);
    }
}

