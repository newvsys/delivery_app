package com.delivery.common.exception;

import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.time.Instant;

/**
 * Builds consistent RFC 7807 {@link ProblemDetail} bodies.
 */
public final class Problems {

    public static final String CODE = "code";
    public static final String TIMESTAMP = "timestamp";

    private Problems() {
    }

    public static ProblemDetail of(ErrorCode code, String detail, String path) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.getStatus(), detail);
        problem.setTitle(code.getStatus().getReasonPhrase());
        problem.setProperty(CODE, code.name());
        problem.setProperty(TIMESTAMP, Instant.now());
        if (path != null) {
            problem.setInstance(URI.create(path));
        }
        return problem;
    }

    public static ProblemDetail of(ErrorCode code, String path) {
        return of(code, code.getDefaultMessage(), path);
    }
}

