package com.frauddetection.transaction.service;

import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Locale;
import java.util.Set;

/**
 * Enforces pagination bounds (max size 100) and per-endpoint sort whitelists (TECH_RULES §7.5).
 */
public final class TransactionPaginationHelper {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    public static final String DEFAULT_SORT_FIELD = "transactionTimestamp";
    public static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "transactionTimestamp",
            "amount",
            "riskScore"
    );

    private TransactionPaginationHelper() {
    }

    /** Validates page, size, and whitelisted sort string and builds a Spring Data {@link Pageable}. */
    public static Pageable toPageable(int page, int size, String sortParam) {
        if (page < 0) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Page index must be 0 or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        Sort sort = parseSort(sortParam);
        return PageRequest.of(page, size, sort);
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Direction.DESC, DEFAULT_SORT_FIELD);
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid sort format. Expected field,asc|desc.");
        }
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Unsupported sort field '" + field + "'. Allowed: transactionTimestamp, amount, riskScore.");
        }
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2 && !parts[1].isBlank()) {
            String dirToken = parts[1].trim().toLowerCase(Locale.ROOT);
            if ("asc".equals(dirToken)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equals(dirToken)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new ApiException(
                        ErrorCode.VALIDATION_ERROR,
                        "Unsupported sort direction '" + parts[1].trim() + "'. Allowed: asc, desc.");
            }
        }
        return Sort.by(direction, field);
    }
}
