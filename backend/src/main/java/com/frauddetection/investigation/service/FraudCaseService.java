package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.investigation.domain.FraudCase;
import com.frauddetection.investigation.dto.ActorSummary;
import com.frauddetection.investigation.dto.AdminAlertDetailResponse;
import com.frauddetection.investigation.dto.FraudCaseDetailResponse;
import com.frauddetection.investigation.dto.FraudCaseListItem;
import com.frauddetection.investigation.repository.FraudCaseRepository;
import com.frauddetection.investigation.repository.FraudCaseSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Read-only query service for persisted fraud cases (DESIGN §8.3, §10.5 D10 & D11).
 */
@Service
@Transactional(readOnly = true)
public class FraudCaseService {

    private static final int MAX_PAGE_SIZE = 100;

    private final FraudCaseRepository fraudCaseRepository;
    private final InvestigationService investigationService;
    private final CustomerQueryService customerQueryService;
    private final UserQueryService userQueryService;

    public FraudCaseService(
            FraudCaseRepository fraudCaseRepository,
            InvestigationService investigationService,
            CustomerQueryService customerQueryService,
            UserQueryService userQueryService) {
        this.fraudCaseRepository = fraudCaseRepository;
        this.investigationService = investigationService;
        this.customerQueryService = customerQueryService;
        this.userQueryService = userQueryService;
    }

    public PageResponse<FraudCaseListItem> listCases(
            InvestigationStatus status,
            Instant from,
            Instant to,
            int page,
            int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "'from' timestamp must not be after 'to'.");
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "decidedAt"));

        Page<FraudCase> casePage = fraudCaseRepository.findAll(
                FraudCaseSpecifications.filter(status, from, to), pageable);

        Set<UUID> customerIds = casePage.getContent().stream()
                .map(FraudCase::getCustomerId)
                .collect(Collectors.toSet());
        Set<UUID> deciderIds = casePage.getContent().stream()
                .map(FraudCase::getDecidedBy)
                .collect(Collectors.toSet());

        Map<UUID, String> customerNames = customerQueryService.findNamesByIds(customerIds);
        Map<UUID, String> deciderNames = userQueryService.findNamesByIds(deciderIds);

        List<FraudCaseListItem> items = casePage.getContent().stream()
                .map(fc -> new FraudCaseListItem(
                        fc.getId(),
                        fc.getCaseNumber() == null ? 0L : fc.getCaseNumber(),
                        fc.getAlertId(),
                        fc.getTransactionId(),
                        fc.getCustomerId(),
                        customerNames.getOrDefault(fc.getCustomerId(), "Unknown"),
                        fc.getStatus(),
                        new ActorSummary(
                                fc.getDecidedBy(),
                                deciderNames.getOrDefault(fc.getDecidedBy(), "Admin")),
                        fc.getDecidedAt()))
                .toList();

        return new PageResponse<>(
                items,
                casePage.getNumber(),
                casePage.getSize(),
                casePage.getTotalElements(),
                casePage.getTotalPages());
    }

    public FraudCaseDetailResponse getCaseDetail(UUID caseId) {
        FraudCase fraudCase = fraudCaseRepository.findById(caseId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Fraud case not found."));
        AdminAlertDetailResponse detail = investigationService.getAlertDetail(fraudCase.getAlertId());
        return new FraudCaseDetailResponse(
                detail.fraudCase(),
                detail.alert(),
                detail.transaction(),
                detail.notes(),
                detail.statusHistory());
    }
}
