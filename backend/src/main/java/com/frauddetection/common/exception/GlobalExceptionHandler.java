package com.frauddetection.common.exception;

import com.frauddetection.common.web.RequestIdFilter;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Translates exceptions into RFC 7807 {@code application/problem+json} responses without leaking internals.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException ex, HttpServletRequest request) {
        if (!ex.getErrors().isEmpty() && ex.getErrorCode() == ErrorCode.VALIDATION_ERROR) {
            ApiError body = ApiError.validation(
                    ex.getMessage(),
                    request.getRequestURI(),
                    resolveRequestId(),
                    ex.getErrors());
            return ResponseEntity.status(ErrorCode.VALIDATION_ERROR.status())
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(body);
        }
        return problem(ex.getErrorCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        List<ApiError.FieldErrorDetail> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiError.FieldErrorDetail(
                        fe.getField(),
                        fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "invalid value"))
                .sorted(Comparator.comparing(ApiError.FieldErrorDetail::field)
                        .thenComparing(ApiError.FieldErrorDetail::message))
                .toList();
        ApiError body = ApiError.validation(
                "One or more fields are invalid.",
                request.getRequestURI(),
                resolveRequestId(),
                fieldErrors
        );
        return ResponseEntity.status(ErrorCode.VALIDATION_ERROR.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request) {
        List<ApiError.FieldErrorDetail> fieldErrors = ex.getConstraintViolations().stream()
                .map(cv -> new ApiError.FieldErrorDetail(
                        cv.getPropertyPath().toString(),
                        cv.getMessage()))
                .sorted(Comparator.comparing(ApiError.FieldErrorDetail::field)
                        .thenComparing(ApiError.FieldErrorDetail::message))
                .toList();
        ApiError body = ApiError.validation(
                "One or more parameters are invalid.",
                request.getRequestURI(),
                resolveRequestId(),
                fieldErrors
        );
        return ResponseEntity.status(ErrorCode.VALIDATION_ERROR.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiError> handleMalformedRequest(Exception ex, HttpServletRequest request) {
        return problem(ErrorCode.MALFORMED_REQUEST, "Request body or parameters are missing or malformed.", request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return problem(ErrorCode.UNAUTHENTICATED, "Authentication is required.", request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return problem(ErrorCode.FORBIDDEN, "You do not have permission to perform this action.", request);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(
            OptimisticLockingFailureException ex,
            HttpServletRequest request) {
        return problem(
                ErrorCode.CONFIG_VERSION_CONFLICT,
                "The resource was modified concurrently; reload and retry.",
                request);
    }

    @ExceptionHandler({
            PessimisticLockingFailureException.class,
            CannotAcquireLockException.class,
            LockTimeoutException.class,
            PessimisticLockException.class
    })
    public ResponseEntity<ApiError> handleLockTimeout(Exception ex, HttpServletRequest request) {
        return problem(
                ErrorCode.PROCESSING_BUSY,
                "The system is busy processing a concurrent request; please retry shortly.",
                request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {
        log.warn("Data integrity conflict on {}: {}", request.getRequestURI(), ex.getMessage());
        return problem(
                ErrorCode.INVALID_STATUS_TRANSITION,
                "The request conflicts with existing data.",
                request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        String requestId = resolveRequestId();
        log.error("Unhandled exception [requestId={}] on {}", requestId, request.getRequestURI(), ex);
        ApiError body = ApiError.of(
                ErrorCode.INTERNAL_ERROR,
                "An unexpected internal error occurred.",
                request.getRequestURI(),
                requestId
        );
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    private ResponseEntity<ApiError> problem(ErrorCode code, String detail, HttpServletRequest request) {
        ApiError body = ApiError.of(code, detail, request.getRequestURI(), resolveRequestId());
        return ResponseEntity.status(code.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    private static String resolveRequestId() {
        String fromMdc = MDC.get(RequestIdFilter.MDC_KEY);
        return (fromMdc != null && !fromMdc.isBlank()) ? fromMdc : UUID.randomUUID().toString();
    }
}
