package com.delivery.common.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class IdentifierNormalizerTest {

    @ParameterizedTest
    @ValueSource(strings = {"9876543210", "09876543210", "919876543210", "+919876543210",
            "+91 98765 43210", "98765-43210", "0091 9876543210", "(+91) 98765.43210"})
    void normalizesIndianMobileNumbersToE164(String input) {
        assertThat(IdentifierNormalizer.normalizePhone(input)).isEqualTo("+919876543210");
        assertThat(IdentifierNormalizer.isValidPhone(input)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+14155552671", "+447911123456"})
    void keepsInternationalNumbers(String input) {
        assertThat(IdentifierNormalizer.normalizePhone(input)).isEqualTo(input);
        assertThat(IdentifierNormalizer.isValidPhone(input)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "5876543210", "98765432", "abcdefghij", "+0123456789", "98765432101"})
    void rejectsInvalidNumbers(String input) {
        assertThat(IdentifierNormalizer.isValidPhone(input)).isFalse();
    }
}

