package com.delivery.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Phone number in E.164 format ({@code +919876543210}) or an Indian mobile number without country code
 * ({@code 9876543210}, {@code 09876543210}, {@code 919876543210}); spaces and dashes are allowed.
 * {@code null} is valid - combine with {@code @NotBlank} when required.
 * The value is normalized to E.164 by {@link com.delivery.common.util.IdentifierNormalizer#normalizePhone}.
 */
@Documented
@Constraint(validatedBy = PhoneNumberValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface PhoneNumber {

    String message() default "must be a valid mobile number, e.g. 9876543210 or +919876543210";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}

