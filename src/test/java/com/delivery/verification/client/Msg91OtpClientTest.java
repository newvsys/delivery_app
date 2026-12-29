package com.delivery.verification.client;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Msg91OtpClientTest {

    @Test
    void sendsIndianNumbersWithCountryCode() {
        assertThat(Msg91OtpClient.toMsg91Identifier("+919876543210")).isEqualTo("919876543210");
    }

    @Test
    void keepsCountryCodeForOtherCountries() {
        assertThat(Msg91OtpClient.toMsg91Identifier("+14155552671")).isEqualTo("14155552671");
    }
}

