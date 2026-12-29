package com.delivery.common.validation;

import com.delivery.common.util.IdentifierNormalizer;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PhoneNumberValidator implements ConstraintValidator<PhoneNumber, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // null / blank is handled by @NotBlank where the field is required
        return value == null || value.isBlank() || IdentifierNormalizer.isValidPhone(value);
    }
}

