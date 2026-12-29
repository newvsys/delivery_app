package com.delivery.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional first-admin bootstrap settings bound from {@code app.bootstrap.admin.*}.
 */
@ConfigurationProperties(prefix = "app.bootstrap.admin")
public record BootstrapAdminProperties(String email, String password, String fullName) {
}

