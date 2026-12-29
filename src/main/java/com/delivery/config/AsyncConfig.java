package com.delivery.config;

import org.springframework.boot.task.ThreadPoolTaskExecutorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Enables {@code @Async} (order e-mails and support chat pushes are sent off the request thread).
 * <p>
 * The executor is declared explicitly: the WebSocket message broker registers its own executors, which makes
 * Spring Boot skip its {@code applicationTaskExecutor}; without this bean {@code @Async} would fall back to an
 * unbounded {@code SimpleAsyncTaskExecutor}. Tuned via {@code spring.task.execution.*}.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = {"applicationTaskExecutor", "taskExecutor"})
    @Primary
    ThreadPoolTaskExecutor applicationTaskExecutor(ThreadPoolTaskExecutorBuilder builder) {
        return builder.build();
    }
}

