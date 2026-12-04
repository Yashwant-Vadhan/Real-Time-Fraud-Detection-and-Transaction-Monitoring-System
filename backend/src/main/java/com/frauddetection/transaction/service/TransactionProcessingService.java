package com.frauddetection.transaction.service;

import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditCommand;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.common.util.TextNormalizer;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.customer.service.CustomerService;
import com.frauddetection.notification.service.NotificationService;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.risk.service.RiskScreeningService;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Single-transaction screening pipeline orchestrator (DESIGN §3.1).
 */
@Service
public class TransactionProcessingService {

    private final CustomerService customerService;
    private final TransactionRepository transactionRepository;
    private final RiskScreeningService riskScreeningService;
    private final RiskAssessmentQueryService riskAssessmentQueryService;
    private final AlertService alertService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final Clock clock;

    public TransactionProcessingService(
            CustomerService customerService,
            TransactionRepository transactionRepository,
            RiskScreeningService riskScreeningService,
            RiskAssessmentQueryService riskAssessmentQueryService,
            AlertService alertService,
            NotificationService notificationService,
            AuditService auditService,
            Clock clock) {
        this.customerService = customerService;
        this.transactionRepository = transactionRepository;
        this.riskScreeningService = riskScreeningService;
        this.riskAssessmentQueryService = riskAssessmentQueryService;
        this.alertService = alertService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Locks the customer profile, screens the candidate transaction through the fraud rule engine,
     * and persists both the transaction and its immutable risk assessment atomically.
     */
    @Transactional
    public TransactionDetailResponse process(ProcessTransactionCommand command) {
        CustomerQueryService.CustomerSummaryView customer = customerService.lockForUpdate(command.customerId());

        Instant now = clock.instant();
        UUID transactionId = UUID.randomUUID();
        BigDecimal normalizedAmount = command.amount().setScale(2, RoundingMode.HALF_UP);
        String merchantTrimmed = command.merchantName().trim();
        String merchantNormalized = TextNormalizer.normalize(merchantTrimmed);
        String locationTrimmed = command.location().trim();
        String locationNormalized = TextNormalizer.normalize(locationTrimmed);
        String registeredLocation = customer.registeredLocation().trim();
        String registeredLocationNormalized = TextNormalizer.normalize(registeredLocation);

        RiskScreeningService.ScreeningOutcome outcome = riskScreeningService.screen(
                new RiskScreeningService.ScreeningRequest(
                        command.customerId(),
                        registeredLocation,
                        registeredLocationNormalized,
                        normalizedAmount,
                        merchantTrimmed,
                        merchantNormalized,
                        command.transactionType().name(),
                        locationTrimmed,
                        locationNormalized,
                        now));

        TransactionStatus txStatus = TransactionStatus.valueOf(outcome.status().name());
        RiskClassification txClassification = RiskClassification.valueOf(outcome.classification().name());

        Transaction transaction = transactionRepository.save(new Transaction(
                transactionId,
                command.customerId(),
                normalizedAmount,
                merchantTrimmed,
                command.transactionType(),
                locationTrimmed,
                now,
                txStatus,
                outcome.riskScore(),
                txClassification,
                command.source(),
                now));

        RiskAssessmentView assessmentView = riskScreeningService.persistAssessment(transaction.getId(), outcome);

        UUID alertId = null;
        if (outcome.classification() == com.frauddetection.risk.domain.RiskClassification.SUSPICIOUS
                || outcome.classification() == com.frauddetection.risk.domain.RiskClassification.HIGH_RISK) {
            UUID assessmentId = riskAssessmentQueryService
                    .findAssessmentIdByTransactionId(transaction.getId())
                    .orElseThrow();
            AlertSummaryView alert = alertService.createAlertSummaryFor(
                    transaction.getId(),
                    command.customerId(),
                    assessmentId,
                    (short) outcome.riskScore(),
                    outcome.classification());
            notificationService.createFor(
                    command.customerId(),
                    alert.id(),
                    transaction.getId(),
                    outcome.classification(),
                    normalizedAmount,
                    merchantTrimmed);
            auditService.record(AuditCommand.system(
                    AuditAction.ALERT_CREATED,
                    "ALERT",
                    alert.id().toString(),
                    Map.of(
                            "transactionId", transaction.getId().toString(),
                            "classification", outcome.classification().name(),
                            "severity", alert.severity().name())));
            alertId = alert.id();
        }

        return TransactionDetailResponse.forCustomer(transaction, assessmentView, alertId);
    }
}
