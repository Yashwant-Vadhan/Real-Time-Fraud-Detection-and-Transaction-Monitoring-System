package com.frauddetection.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorCodeTest {

    @Test
    void containsExactDesignSection10Codes() {
        Set<String> expected = Set.of(
                "VALIDATION_ERROR",
                "MALFORMED_REQUEST",
                "UNAUTHENTICATED",
                "INVALID_CREDENTIALS",
                "FORBIDDEN",
                "NOT_FOUND",
                "EMAIL_ALREADY_REGISTERED",
                "CONFIG_VERSION_CONFLICT",
                "INVALID_STATUS_TRANSITION",
                "SIMULATION_ALREADY_RUNNING",
                "SIMULATION_CAPACITY_REACHED",
                "SIMULATION_CAP_REACHED",
                "SCENARIO_NOT_READY",
                "ACCOUNT_LOCKED",
                "INTERNAL_ERROR",
                "PROCESSING_BUSY"
        );

        Set<String> actual = Arrays.stream(ErrorCode.values())
                .map(Enum::name)
                .collect(Collectors.toSet());

        assertThat(actual).isEqualTo(expected);
        assertThat(ErrorCode.VALIDATION_ERROR.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ErrorCode.ACCOUNT_LOCKED.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(ErrorCode.PROCESSING_BUSY.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(ErrorCode.VALIDATION_ERROR.typeUri())
                .isEqualTo("https://fraud-detection.local/errors/validation-error");
    }
}
