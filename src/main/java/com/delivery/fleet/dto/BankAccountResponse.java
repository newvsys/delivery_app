package com.delivery.fleet.dto;

import com.delivery.fleet.model.BankAccount;
import io.swagger.v3.oas.annotations.media.Schema;

/** Bank account with the account number masked (only the last 4 digits are shown). */
public record BankAccountResponse(
        String accountHolderName,
        @Schema(example = "XXXXXXXX9012")
        String accountNumber,
        String ifsc) {

    public static BankAccountResponse from(BankAccount account) {
        if (account == null || account.getAccountNumber() == null) {
            return null;
        }
        return new BankAccountResponse(account.getAccountHolderName(), mask(account.getAccountNumber()), account.getIfsc());
    }

    static String mask(String value) {
        if (value.length() <= 4) {
            return "XXXX";
        }
        return "X".repeat(value.length() - 4) + value.substring(value.length() - 4);
    }
}

