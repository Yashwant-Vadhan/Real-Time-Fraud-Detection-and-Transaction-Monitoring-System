package com.frauddetection.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Locale;

/**
 * Canonical API error codes defined in DESIGN §10.1.
 */
public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Validation failed"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request"),

    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid credentials"),

    FORBIDDEN(HttpStatus.FORBIDDEN, "Access denied"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),

    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "Email already registered"),
    CONFIG_VERSION_CONFLICT(HttpStatus.CONFLICT, "Configuration version conflict"),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "Invalid status transition"),
    SIMULATION_ALREADY_RUNNING(HttpStatus.CONFLICT, "Simulation already running"),
    SIMULATION_CAPACITY_REACHED(HttpStatus.CONFLICT, "Simulation capacity reached"),
    SIMULATION_CAP_REACHED(HttpStatus.CONFLICT, "Simulation cap reached"),
    SCENARIO_NOT_READY(HttpStatus.CONFLICT, "Scenario not ready"),

    ACCOUNT_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "Account locked"),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error"),
    PROCESSING_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "Processing busy");

    private static final String ERROR_TYPE_PREFIX = "https://fraud-detection.local/errors/";

    private final HttpStatus status;
    private final String defaultTitle;

    ErrorCode(HttpStatus status, String defaultTitle) {
        this.status = status;
        this.defaultTitle = defaultTitle;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultTitle() {
        return defaultTitle;
    }

    public String typeUri() {
        return ERROR_TYPE_PREFIX + name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
