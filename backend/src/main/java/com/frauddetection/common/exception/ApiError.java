package com.frauddetection.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * RFC 7807 Problem Details payload returned as {@code application/problem+json}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        String type,
        String title,
        int status,
        String code,
        String detail,
        String instance,
        Instant timestamp,
        String requestId,
        List<FieldErrorDetail> errors
) {
    /**
     * Field-level validation error entry.
     */
    public record FieldErrorDetail(String field, String message) {
    }

    /**
     * Builds an {@link ApiError} without field-level validation details.
     */
    public static ApiError of(ErrorCode errorCode, String detail, String instance, String requestId) {
        return new ApiError(
                errorCode.typeUri(),
                errorCode.defaultTitle(),
                errorCode.status().value(),
                errorCode.name(),
                detail,
                instance,
                Instant.now(),
                requestId,
                null
        );
    }

    /**
     * Builds a validation {@link ApiError} with field-level details.
     */
    public static ApiError validation(
            String detail,
            String instance,
            String requestId,
            List<FieldErrorDetail> errors) {
        return new ApiError(
                ErrorCode.VALIDATION_ERROR.typeUri(),
                ErrorCode.VALIDATION_ERROR.defaultTitle(),
                ErrorCode.VALIDATION_ERROR.status().value(),
                ErrorCode.VALIDATION_ERROR.name(),
                detail,
                instance,
                Instant.now(),
                requestId,
                errors
        );
    }
}
