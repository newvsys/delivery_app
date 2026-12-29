package com.delivery.fleet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payout bank account. Never returned unmasked by the API.
 * NOTE: consider column-level encryption (e.g. a JPA AttributeConverter backed by a KMS key) before production.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class BankAccount {

    @Column(name = "bank_account_holder_name", length = 100)
    private String accountHolderName;

    @Column(name = "bank_account_number", length = 34)
    private String accountNumber;

    @Column(name = "bank_ifsc", length = 11)
    private String ifsc;
}

