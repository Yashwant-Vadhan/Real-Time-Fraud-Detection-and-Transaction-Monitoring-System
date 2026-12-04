package com.frauddetection.common.exception;

import java.util.List;

/**
 * Domain/application exception carrying a canonical {@link ErrorCode}.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<ApiError.FieldErrorDetail> errors;

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }

    public ApiException(ErrorCode errorCode, String message, List<ApiError.FieldErrorDetail> errors) {
        super(message);
        this.errorCode = errorCode;
        this.errors = errors == null ? List.of() : List.copyOf(errors);
    }

    public ApiException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.errors = List.of();
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public List<ApiError.FieldErrorDetail> getErrors() {
        return errors;
    }
}
