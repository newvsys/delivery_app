package com.delivery.fleet.model;
import java.util.EnumSet;
import java.util.Set;
/**
 * Onboarding / KYC status of a delivery partner, delivery person, food vendor, fulfilment center or vehicle.
 * <pre>
 *   PENDING --approve--> ACTIVE --suspend--> SUSPENDED --re-activate--> ACTIVE
 *      |                                        |
 *      +--reject--> REJECTED <------reject------+
 *                     |
 *                     +--re-open (or new document uploaded)--> PENDING
 * </pre>
 * Only ACTIVE accounts can operate; all others can sign in and see their status and documents.
 */
public enum VerificationStatus {
    /** Registered, waiting for an administrator to review the details and documents. */
    PENDING,
    /** Approved by an administrator; the account can operate. */
    ACTIVE,
    /** Not approved (see the verification note). New documents re-open the review. */
    REJECTED,
    /** Previously active, temporarily blocked by an administrator. */
    SUSPENDED;
    /** Statuses an administrator may move to from this status. */
    public Set<VerificationStatus> allowedTransitions() {
        return switch (this) {
            case PENDING -> EnumSet.of(ACTIVE, REJECTED);
            case ACTIVE -> EnumSet.of(SUSPENDED);
            case SUSPENDED -> EnumSet.of(ACTIVE, REJECTED);
            case REJECTED -> EnumSet.of(PENDING, ACTIVE);
        };
    }
    public boolean canTransitionTo(VerificationStatus target) {
        return allowedTransitions().contains(target);
    }
    public boolean isActive() {
        return this == ACTIVE;
    }
}