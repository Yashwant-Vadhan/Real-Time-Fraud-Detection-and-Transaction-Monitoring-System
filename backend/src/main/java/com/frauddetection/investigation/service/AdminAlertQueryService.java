package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.investigation.dto.AdminAlertListItem;
import com.frauddetection.risk.domain.RiskClassification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Admin read-only query service for fraud alerts (DESIGN §10.5 D6).
 */
@Service
@Transactional(readOnly = true)
public class AdminAlertQueryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_SORT_FIELD = "createdAt";
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "riskScore");

    private final AlertQueryService alertQueryService;
    private final CustomerQueryService customerQueryService;

    public AdminAlertQueryService(
            AlertQueryService alertQueryService,
            CustomerQueryService customerQueryService) {
        this.alertQueryService = alertQueryService;
        this.customerQueryService = customerQueryService;
    }

    public PageResponse<AdminAlertListItem> listAlerts(
            InvestigationStatus investigationStatus,
            RiskClassification riskClassification,
            UUID customerId,
            Instant from,
            Instant to,
            int page,
            int size,
            String sortParam) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "'from' timestamp must not be after 'to'.");
        }
        Pageable pageable = toPageable(page, size, sortParam);

        Page<AlertSummaryView> alertPage = alertQueryService.findAlerts(
                investigationStatus, riskClassification, customerId, from, to, pageable);

        Set<UUID> customerIds = alertPage.getContent().stream()
                .map(AlertSummaryView::customerId)
                .collect(Collectors.toSet());
        Map<UUID, String> customerNames = customerQueryService.findNamesByIds(customerIds);

        List<AdminAlertListItem> items = alertPage.getContent().stream()
                .map(a -> new AdminAlertListItem(
                        a.id(),
                        a.transactionId(),
                        a.customerId(),
                        customerNames.getOrDefault(a.customerId(), "Unknown"),
                        a.riskScore(),
                        a.riskClassification(),
                        a.severity(),
                        a.investigationStatus(),
                        a.createdAt()))
                .toList();

        return new PageResponse<>(
                items,
                alertPage.getNumber(),
                alertPage.getSize(),
                alertPage.getTotalElements(),
                alertPage.getTotalPages());
    }

    private static Pageable toPageable(int page, int size, String sortParam) {
        if (page < 0) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Page index must be 0 or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        return PageRequest.of(page, size, parseSort(sortParam));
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
                    "Unsupported sort field '" + field + "'. Allowed: createdAt, riskScore.");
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
