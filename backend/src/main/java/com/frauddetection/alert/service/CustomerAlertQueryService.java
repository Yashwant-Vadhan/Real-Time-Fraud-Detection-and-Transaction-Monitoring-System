package com.frauddetection.alert.service;

import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.CustomerAlertDetailResponse;
import com.frauddetection.alert.dto.CustomerAlertListItem;
import com.frauddetection.alert.dto.CustomerAlertTransactionSummary;
import com.frauddetection.alert.repository.FraudAlertRepository;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Customer-scoped read-only alert query service (DESIGN §10.4 C6 & C7).
 */
@Service
@Transactional(readOnly = true)
public class CustomerAlertQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final FraudAlertRepository alertRepository;
    private final CustomerQueryService customerQueryService;
    private final TransactionQueryService transactionQueryService;
    private final RiskAssessmentQueryService riskAssessmentQueryService;

    public CustomerAlertQueryService(
            FraudAlertRepository alertRepository,
            CustomerQueryService customerQueryService,
            TransactionQueryService transactionQueryService,
            RiskAssessmentQueryService riskAssessmentQueryService) {
        this.alertRepository = alertRepository;
        this.customerQueryService = customerQueryService;
        this.transactionQueryService = transactionQueryService;
        this.riskAssessmentQueryService = riskAssessmentQueryService;
    }

    public PageResponse<CustomerAlertListItem> listForCustomer(
            UUID userId,
            InvestigationStatus investigationStatus,
            int page,
            int size) {
        if (page < 0) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Page index must be 0 or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }

        UUID customerId = resolveCustomerId(userId);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<FraudAlert> alertPage = investigationStatus != null
                ? alertRepository.findByCustomerIdAndInvestigationStatus(customerId, investigationStatus, pageable)
                : alertRepository.findByCustomerId(customerId, pageable);

        Set<UUID> txIds = alertPage.getContent().stream()
                .map(FraudAlert::getTransactionId)
                .collect(Collectors.toSet());
        Map<UUID, TransactionQueryService.CustomerTransactionSummaryView> txMap =
                transactionQueryService.findCustomerSummariesByIds(customerId, txIds);

        List<CustomerAlertListItem> items = alertPage.getContent().stream()
                .map(alert -> new CustomerAlertListItem(
                        alert.getId(),
                        alert.getTransactionId(),
                        alert.getRiskScore(),
                        alert.getRiskClassification(),
                        alert.getSeverity(),
                        alert.getInvestigationStatus(),
                        alert.getCreatedAt(),
                        toTxSummary(txMap.get(alert.getTransactionId()))))
                .toList();

        return new PageResponse<>(
                items,
                alertPage.getNumber(),
                alertPage.getSize(),
                alertPage.getTotalElements(),
                alertPage.getTotalPages());
    }

    public CustomerAlertDetailResponse getDetailForCustomer(UUID userId, UUID alertId) {
        UUID customerId = resolveCustomerId(userId);
        FraudAlert alert = alertRepository.findByIdAndCustomerId(alertId, customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Alert not found."));

        TransactionQueryService.CustomerTransactionSummaryView txSummary = transactionQueryService
                .findCustomerSummariesByIds(customerId, List.of(alert.getTransactionId()))
                .get(alert.getTransactionId());
        RiskAssessmentView assessmentView = riskAssessmentQueryService
                .findCustomerViewByTransactionId(alert.getTransactionId())
                .orElse(null);

        return new CustomerAlertDetailResponse(
                alert.getId(),
                alert.getTransactionId(),
                alert.getRiskScore(),
                alert.getRiskClassification(),
                alert.getSeverity(),
                alert.getInvestigationStatus(),
                alert.getCreatedAt(),
                toTxSummary(txSummary),
                assessmentView);
    }

    private UUID resolveCustomerId(UUID userId) {
        return customerQueryService.findCustomerIdByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer profile not found."));
    }

    private static CustomerAlertTransactionSummary toTxSummary(
            TransactionQueryService.CustomerTransactionSummaryView tx) {
        if (tx == null) {
            return null;
        }
        return new CustomerAlertTransactionSummary(
                tx.amount(),
                tx.merchantName(),
                tx.transactionTimestamp(),
                tx.status().name());
    }
}
