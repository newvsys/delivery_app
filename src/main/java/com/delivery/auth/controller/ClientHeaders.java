package com.delivery.auth.controller;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks endpoints (or whole controllers) that read the {@code X-Client-Type} / {@code X-Device-Name}
 * headers, so they are documented in OpenAPI.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface ClientHeaders {
}

