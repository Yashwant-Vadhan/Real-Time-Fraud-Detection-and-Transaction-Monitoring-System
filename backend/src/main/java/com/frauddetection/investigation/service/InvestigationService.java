package com.frauddetection.investigation.service;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.AlertStatusHistoryView;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.exception.ApiError;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.investigation.domain.FraudCase;
import com.frauddetection.investigation.dto.ActorSummary;
import com.frauddetection.investigation.dto.AdminAlertDetailResponse;
import com.frauddetection.investigation.dto.AdminAlertListItem;
import com.frauddetection.investigation.dto.CustomerPanelView;
import com.frauddetection.investigation.dto.FraudCaseSummaryView;
import com.frauddetection.investigation.dto.InvestigationNoteView;
import com.frauddetection.investigation.dto.InvestigationStatusHistoryView;
import com.frauddetection.investigation.repository.FraudCaseRepository;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.service.AdminTransactionQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Manages the alert investigation state machine (DESIGN §8.2–8.3, §10.5 D7/D9).
 */
@Service
public class InvestigationService {

    private static final int FINDINGS_MIN = 10;
    private static final int FINDINGS_MAX = 2000;
    private static final int REASON_MIN = 5;
    private static final int REASON_MAX = 500;

    private final AlertService alertService;
    private final AlertQueryService alertQueryService;
    private final FraudCaseRepository fraudCaseRepository;
    private final InvestigationNoteService noteService;
    private final AdminTransactionQueryService adminTransactionQueryService;
    private final CustomerQueryService customerQueryService;
    private final UserQueryService userQueryService;
    private final AuditService auditService;
    private final Clock clock;

    public InvestigationService(
            AlertService alertService,
            AlertQueryService alertQueryService,
            FraudCaseRepository fraudCaseRepository,
            InvestigationNoteService noteService,
            AdminTransactionQueryService adminTransactionQueryService,
            CustomerQueryService customerQueryService,
            UserQueryService userQueryService,
            AuditService auditService,
            Clock clock) {
        this.alertService = alertService;
        this.alertQueryService = alertQueryService;
        this.fraudCaseRepository = fraudCaseRepository;
        this.noteService = noteService;
        this.adminTransactionQueryService = adminTransactionQueryService;
        this.customerQueryService = customerQueryService;
        this.userQueryService = userQueryService;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Transitions an alert's investigation status, inserts a history row, creates/mirrors the
     * fraud case, and records {@code ALERT_STATUS_CHANGED} in a single transaction.
     */
    @Transactional
    public AdminAlertDetailResponse changeStatus(
            UUID alertId,
            UUID adminId,
            InvestigationStatus targetStatus,
            String findings,
            String reason) {
        Objects.requireNonNull(alertId, "alertId must not be null");
        Objects.requireNonNull(adminId, "adminId must not be null");
        Objects.requireNonNull(targetStatus, "targetStatus must not be null");

        AlertSummaryView alert = alertQueryService.findById(alertId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Fraud alert not found."));

        InvestigationStatus currentStatus = alert.investigationStatus();
        validateTransition(currentStatus, targetStatus);

        boolean finalizing = targetStatus == InvestigationStatus.CONFIRMED_FRAUD
                || targetStatus == InvestigationStatus.FALSE_POSITIVE;
        String comment = finalizing
                ? requireLength(findings, "findings", FINDINGS_MIN, FINDINGS_MAX)
                : requireLength(reason, "reason", REASON_MIN, REASON_MAX);

        Instant now = clock.instant();
        AlertSummaryView updatedAlert = alertService.transitionInvestigationStatus(
                alertId, adminId, targetStatus, comment, now);

        FraudCase fraudCase = syncFraudCase(updatedAlert, targetStatus, comment, adminId, now, finalizing);

        String actorEmail = userQueryService.findById(adminId)
                .map(UserQueryService.UserSummaryView::email)
                .orElse(null);

        auditService.record(new AuditCommand(
                AuditAction.ALERT_STATUS_CHANGED,
                adminId,
                actorEmail,
                "ADMIN",
                "ALERT",
                alertId.toString(),
                Map.of(
                        "fromStatus", currentStatus.name(),
                        "toStatus", targetStatus.name(),
                        "caseId", fraudCase.getId().toString())));

        return assembleDetail(updatedAlert, fraudCase);
    }

    /**
     * Returns the full D7 alert detail view.
     */
    @Transactional(readOnly = true)
    public AdminAlertDetailResponse getAlertDetail(UUID alertId) {
        AlertSummaryView alert = alertQueryService.findById(alertId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Fraud alert not found."));
        FraudCase fraudCase = fraudCaseRepository.findByAlertId(alertId).orElse(null);
        return assembleDetail(alert, fraudCase);
    }

    private FraudCase syncFraudCase(
            AlertSummaryView alert,
            InvestigationStatus targetStatus,
            String comment,
            UUID adminId,
            Instant now,
            boolean finalizing) {
        FraudCase existing = fraudCaseRepository.findByAlertId(alert.id()).orElse(null);
        if (finalizing) {
            if (existing == null) {
                FraudCase created = new FraudCase(
                        UUID.randomUUID(),
                        alert.id(),
                        alert.transactionId(),
                        alert.customerId(),
                        targetStatus,
                        comment,
                        adminId,
                        now,
                        now,
                        now);
                return fraudCaseRepository.saveAndFlush(created);
            }
            existing.recordDecision(targetStatus, comment, adminId, now);
            return fraudCaseRepository.save(existing);
        }

        if (existing == null) {
            throw new ApiException(
                    ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot reopen an alert without an existing fraud case.");
        }
        existing.reopen(now);
        return fraudCaseRepository.save(existing);
    }

    private AdminAlertDetailResponse assembleDetail(AlertSummaryView alert, FraudCase fraudCase) {
        TransactionDetailResponse transaction = adminTransactionQueryService.getDetailForAdmin(alert.transactionId());

        CustomerQueryService.CustomerSummaryView customerSummary = customerQueryService
                .findSummaryByCustomerId(alert.customerId())
                .orElse(null);
        UserQueryService.UserSummaryView customerUser = customerSummary != null
                ? userQueryService.findById(customerSummary.userId()).orElse(null)
                : null;
        String customerName = customerUser != null ? customerUser.name() : "Unknown";
        String customerEmail = customerUser != null ? customerUser.email() : "";
        String registeredLocation = customerSummary != null ? customerSummary.registeredLocation() : "";
        long totalTransactions = adminTransactionQueryService.countByCustomerId(alert.customerId());

        List<InvestigationNoteView> notes = noteService.findByAlertId(alert.id());
        List<AlertStatusHistoryView> historyRows = alertQueryService.findStatusHistoryViews(alert.id());

        Set<UUID> actorIds = new HashSet<>();
        for (AlertStatusHistoryView row : historyRows) {
            if (row.changedBy() != null) {
                actorIds.add(row.changedBy());
            }
        }
        if (fraudCase != null) {
            actorIds.add(fraudCase.getDecidedBy());
        }
        Map<UUID, String> actorNames = userQueryService.findNamesByIds(actorIds);

        List<InvestigationStatusHistoryView> historyViews = historyRows.stream()
                .map(row -> new InvestigationStatusHistoryView(
                        row.fromStatus(),
                        row.toStatus(),
                        row.changedBy() == null
                                ? null
                                : new ActorSummary(row.changedBy(), actorNames.getOrDefault(row.changedBy(), "Admin")),
                        row.comment(),
                        row.changedAt()))
                .toList();

        FraudCaseSummaryView caseView = fraudCase == null
                ? null
                : new FraudCaseSummaryView(
                        fraudCase.getId(),
                        fraudCase.getCaseNumber() == null ? 0L : fraudCase.getCaseNumber(),
                        fraudCase.getStatus(),
                        fraudCase.getFinalFindings(),
                        new ActorSummary(
                                fraudCase.getDecidedBy(),
                                actorNames.getOrDefault(fraudCase.getDecidedBy(), "Admin")),
                        fraudCase.getDecidedAt());

        AdminAlertListItem alertView = new AdminAlertListItem(
                alert.id(),
                alert.transactionId(),
                alert.customerId(),
                customerName,
                alert.riskScore(),
                alert.riskClassification(),
                alert.severity(),
                alert.investigationStatus(),
                alert.createdAt());

        CustomerPanelView customerPanel = new CustomerPanelView(
                alert.customerId(),
                customerName,
                customerEmail,
                registeredLocation,
                totalTransactions);

        return new AdminAlertDetailResponse(
                alertView,
                transaction,
                customerPanel,
                notes,
                historyViews,
                caseView);
    }

    private static void validateTransition(InvestigationStatus current, InvestigationStatus target) {
        boolean legal = switch (current) {
            case UNDER_INVESTIGATION -> target == InvestigationStatus.CONFIRMED_FRAUD
                    || target == InvestigationStatus.FALSE_POSITIVE;
            case CONFIRMED_FRAUD, FALSE_POSITIVE -> target == InvestigationStatus.UNDER_INVESTIGATION;
        };
        if (!legal) {
            throw new ApiException(
                    ErrorCode.INVALID_STATUS_TRANSITION,
                    "Cannot transition alert from " + current + " to " + target + ".");
        }
    }

    private static String requireLength(String raw, String fieldName, int min, int max) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Validation failed.",
                    List.of(new ApiError.FieldErrorDetail(
                            fieldName,
                            fieldName + " must be between " + min + " and " + max + " characters")));
        }
        return trimmed;
    }
}
