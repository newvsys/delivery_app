package com.delivery.fleet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Payout bank account (India). */
public record BankAccountRequest(
        @Schema(example = "Speedy Logistics Pvt Ltd")
        @NotBlank @Size(max = 100)
        String accountHolderName,

        @Schema(example = "123456789012")
        @NotBlank
        @Pattern(regexp = "^\\d{9,18}$", message = "must be 9 to 18 digits")
        String accountNumber,

        @Schema(example = "HDFC0001234")
        @NotBlank
        @Pattern(regexp = "^[A-Za-z]{4}0[A-Za-z0-9]{6}$", message = "must be a valid IFSC, e.g. HDFC0001234")
        String ifsc) {

    /** Never leak the account number into logs. */
    @Override
    public String toString() {
        return "BankAccountRequest[accountHolderName=" + accountHolderName + ", accountNumber=***, ifsc=" + ifsc + "]";
    }
}

