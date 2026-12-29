package com.delivery.user.service;

import com.delivery.config.BootstrapAdminProperties;
import com.delivery.security.PasswordPolicy;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.user.model.UserStatus;
import com.delivery.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import static com.delivery.common.util.IdentifierNormalizer.normalizeEmail;

/**
 * Creates the first ADMIN account from {@code BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD}
 * when it does not exist yet. Remove the env vars after the first start.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final BootstrapAdminProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(properties.email()) || !StringUtils.hasText(properties.password())) {
            return;
        }
        String email = normalizeEmail(properties.email());
        if (userRepository.existsByEmail(email)) {
            return;
        }
        if (properties.password().length() < 12) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters.");
        }
        PasswordPolicy.validate(properties.password());

        User admin = new User();
        admin.setEmail(email);
        admin.setFullName(StringUtils.hasText(properties.fullName()) ? properties.fullName() : "Administrator");
        admin.setPasswordHash(passwordEncoder.encode(properties.password()));
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setEmailVerified(true);
        userRepository.save(admin);
        log.warn("Bootstrap ADMIN account created for {}. Remove BOOTSTRAP_ADMIN_* variables now.", email);
    }
}

