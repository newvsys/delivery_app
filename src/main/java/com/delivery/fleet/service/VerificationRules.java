package com.delivery.fleet.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.fleet.dto.VerificationDecisionRequest;
import com.delivery.fleet.model.DocumentStatus;
import com.delivery.fleet.model.VerificationStatus;

import java.util.Collection;
import java.util.stream.Collectors;

/**
 * Onboarding rules shared by delivery partners, delivery persons, food vendors and fulfilment centers:
 * accounts start PENDING, only an administrator can make them ACTIVE, and only ACTIVE accounts can operate.
 */
public final class VerificationRules {

    private VerificationRules() {
    }

    /** Throws {@link ErrorCode#ACCOUNT_NOT_ACTIVE} unless the account has been approved (ACTIVE). */
    public static void requireActive(VerificationStatus status) {
        if (status != VerificationStatus.ACTIVE) {
            throw new ApiException(ErrorCode.ACCOUNT_NOT_ACTIVE,
                    "Your account is " + status + ". An administrator must review and approve your details and "
                            + "documents before you can use this feature.");
        }
    }

    /**
     * Validates an admin decision: the status change must be allowed, REJECTED / SUSPENDED need a note, and
     * activation needs every document reviewed and at least one verified.
     */
    public static void validateDecision(VerificationStatus current, VerificationDecisionRequest decision,
                                        Collection<DocumentStatus> documentStatuses) {
        VerificationStatus target = decision.status();
        if (!current.canTransitionTo(target)) {
            throw new ApiException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot change the status from " + current + " to " + target + ". Allowed: "
                            + current.allowedTransitions().stream().map(Enum::name).collect(Collectors.joining(", "))
                            + ".");
        }
        if ((target == VerificationStatus.REJECTED || target == VerificationStatus.SUSPENDED)
                && (decision.note() == null || decision.note().isBlank())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "note is required when rejecting or suspending.");
        }
        if (target == VerificationStatus.ACTIVE) {
            boolean anyPending = documentStatuses.contains(DocumentStatus.PENDING);
            boolean anyVerified = documentStatuses.contains(DocumentStatus.VERIFIED);
            if (anyPending || !anyVerified) {
                throw new ApiException(ErrorCode.DOCUMENTS_PENDING_REVIEW);
            }
        }
    }

    /** A rejected account that submits a new document goes back to PENDING for another review. */
    public static VerificationStatus afterNewDocument(VerificationStatus current) {
        return current == VerificationStatus.REJECTED ? VerificationStatus.PENDING : current;
    }
}

