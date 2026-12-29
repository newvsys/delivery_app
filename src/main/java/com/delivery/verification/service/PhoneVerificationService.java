package com.delivery.verification.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.IdentifierNormalizer;
import com.delivery.config.PhoneVerificationProperties;
import com.delivery.user.repository.UserRepository;
import com.delivery.verification.client.Msg91OtpClient;
import com.delivery.verification.model.PhoneVerification;
import com.delivery.verification.model.PhoneVerificationPurpose;
import com.delivery.verification.model.PhoneVerificationStatus;
import com.delivery.verification.repository.PhoneVerificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * OTP based phone number verification using MSG91.
 * <ol>
 *     <li>{@link #send(String)} - sends an OTP and returns a verification id</li>
 *     <li>{@link #resend(UUID)} - optionally resends the OTP</li>
 *     <li>{@link #verify(UUID, String)} - checks the OTP and marks the verification VERIFIED</li>
 *     <li>{@link #consume(UUID, String)} - called by registration; single use</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhoneVerificationService {

    private final Msg91OtpClient msg91;
    private final PhoneVerificationRepository repository;
    private final UserRepository userRepository;
    private final PhoneVerificationProperties properties;

    /**
     * Registration OTP: the number must not belong to an account yet.
     * Not transactional on purpose: the slow MSG91 call must not hold a DB connection / transaction.
     */
    public PhoneVerification send(String rawPhone) {
        String phone = IdentifierNormalizer.normalizePhone(rawPhone);
        if (userRepository.existsByPhone(phone)) {
            throw new ApiException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        return sendOtp(phone, PhoneVerificationPurpose.REGISTRATION);
    }

    /**
     * Login / password-reset OTP for the (already registered) number of an account. The caller checks that the
     * account exists. Not transactional: the slow MSG91 call must not hold a DB connection / transaction.
     *
     * @param normalizedPhone E.164 phone number of the account
     */
    public PhoneVerification sendForAccount(String normalizedPhone, PhoneVerificationPurpose purpose) {
        if (purpose == PhoneVerificationPurpose.REGISTRATION) {
            throw new IllegalArgumentException("Use send(...) for registration OTPs");
        }
        return sendOtp(normalizedPhone, purpose);
    }

    private PhoneVerification sendOtp(String phone, PhoneVerificationPurpose purpose) {
        Instant now = Instant.now();
        if (repository.countByPhoneAndCreatedAtAfter(phone, now.minus(Duration.ofHours(1)))
                >= properties.maxSendsPerHour()) {
            throw new ApiException(ErrorCode.OTP_LIMIT_EXCEEDED);
        }

        String reqId = msg91.sendOtp(phone);

        PhoneVerification verification = new PhoneVerification();
        verification.setPhone(phone);
        verification.setProviderReqId(reqId);
        verification.setPurpose(purpose);
        verification.setStatus(PhoneVerificationStatus.PENDING);
        verification.setExpiresAt(now.plus(properties.ttl()));
        verification = repository.save(verification);
        log.info("Phone OTP sent: verificationId={} purpose={}", verification.getId(), purpose);
        return verification;
    }

    /** Resends the OTP of a pending verification (any purpose). */
    @Transactional(noRollbackFor = ApiException.class)
    public PhoneVerification resend(UUID verificationId) {
        PhoneVerification verification = lockPending(verificationId, null);
        if (verification.getResendCount() >= properties.maxResends()) {
            throw new ApiException(ErrorCode.OTP_LIMIT_EXCEEDED);
        }
        verification.setResendCount(verification.getResendCount() + 1);
        msg91.retryOtp(verification.getProviderReqId());
        log.info("Phone OTP resent: verificationId={} resendCount={}", verificationId, verification.getResendCount());
        return verification;
    }

    /**
     * Verifies a REGISTRATION OTP (step 2 of registration).
     * Commits the incremented attempt counter even when the OTP is wrong, so brute forcing is bounded.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public PhoneVerification verify(UUID verificationId, String otp) {
        PhoneVerification verification = lockPending(verificationId, PhoneVerificationPurpose.REGISTRATION);
        checkOtp(verification, otp);
        verification.setStatus(PhoneVerificationStatus.VERIFIED);
        verification.setVerifiedAt(Instant.now());
        log.info("Phone verified: verificationId={}", verificationId);
        return verification;
    }

    /**
     * Checks the OTP of a LOGIN / PASSWORD_RESET verification and marks it CONSUMED (single use) in one step.
     * Must run inside the caller's transaction, which must not roll back on {@link ApiException} so that the
     * attempt counter of a wrong OTP is kept.
     *
     * @return the consumed verification (its phone identifies the account)
     */
    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
    public PhoneVerification verifyAndConsume(UUID verificationId, String otp, PhoneVerificationPurpose purpose) {
        PhoneVerification verification = lockPending(verificationId, purpose);
        checkOtp(verification, otp);
        Instant now = Instant.now();
        verification.setStatus(PhoneVerificationStatus.CONSUMED);
        verification.setVerifiedAt(now);
        verification.setConsumedAt(now);
        log.info("Phone OTP verified and used: verificationId={} purpose={}", verificationId, purpose);
        return verification;
    }

    private void checkOtp(PhoneVerification verification, String otp) {
        if (verification.getVerifyAttempts() >= properties.maxVerifyAttempts()) {
            throw new ApiException(ErrorCode.OTP_LIMIT_EXCEEDED);
        }
        verification.setVerifyAttempts(verification.getVerifyAttempts() + 1);
        if (!msg91.verifyOtp(verification.getProviderReqId(), otp)) {
            throw new ApiException(ErrorCode.INVALID_OTP);
        }
    }

    /**
     * Marks a VERIFIED registration verification as used for the given phone number. Must run inside the
     * registration transaction so that a failed registration rolls the verification back to VERIFIED (re-usable).
     *
     * @param normalizedPhone phone number of the account being registered (normalized)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void consume(UUID verificationId, String normalizedPhone) {
        PhoneVerification verification = repository.findByIdForUpdate(verificationId)
                .orElseThrow(() -> new ApiException(ErrorCode.PHONE_VERIFICATION_REQUIRED));
        if (verification.getStatus() != PhoneVerificationStatus.VERIFIED
                || verification.getPurpose() != PhoneVerificationPurpose.REGISTRATION
                || !verification.getPhone().equals(normalizedPhone)) {
            throw new ApiException(ErrorCode.PHONE_VERIFICATION_REQUIRED);
        }
        Instant now = Instant.now();
        if (verification.isExpired(now)) {
            throw new ApiException(ErrorCode.PHONE_VERIFICATION_EXPIRED);
        }
        verification.setStatus(PhoneVerificationStatus.CONSUMED);
        verification.setConsumedAt(now);
    }

    /**
     * Checks that a registration verification is VERIFIED and not expired (i.e. still usable for a registration), so
     * files can be uploaded for that registration before the account exists. Read-only; does not consume it.
     */
    @Transactional(readOnly = true)
    public void requireUsableForRegistration(UUID verificationId) {
        PhoneVerification verification = repository.findById(verificationId)
                .orElseThrow(() -> new ApiException(ErrorCode.PHONE_VERIFICATION_REQUIRED));
        if (verification.getStatus() != PhoneVerificationStatus.VERIFIED
                || verification.getPurpose() != PhoneVerificationPurpose.REGISTRATION) {
            throw new ApiException(ErrorCode.PHONE_VERIFICATION_REQUIRED);
        }
        if (verification.isExpired(Instant.now())) {
            throw new ApiException(ErrorCode.PHONE_VERIFICATION_EXPIRED);
        }
    }

    /**
     * @param purpose required purpose, or {@code null} for any purpose. A verification of another purpose is
     *                reported as not found, so ids of one flow cannot be used in another.
     */
    private PhoneVerification lockPending(UUID verificationId, PhoneVerificationPurpose purpose) {
        PhoneVerification verification = repository.findByIdForUpdate(verificationId)
                .filter(v -> purpose == null || v.getPurpose() == purpose)
                .orElseThrow(() -> new ApiException(ErrorCode.PHONE_VERIFICATION_NOT_FOUND));
        if (verification.getStatus() != PhoneVerificationStatus.PENDING
                || verification.isExpired(Instant.now())) {
            throw new ApiException(ErrorCode.PHONE_VERIFICATION_EXPIRED);
        }
        return verification;
    }
}