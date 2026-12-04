package com.frauddetection.alert;

import com.frauddetection.alert.domain.AlertSeverity;
import com.frauddetection.alert.domain.FraudAlert;
import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.domain.InvestigationStatusHistory;
import com.frauddetection.alert.dto.AlertSummaryView;
import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.alert.service.AlertService;
import com.frauddetection.risk.domain.AssessmentConfigSnapshot;
import com.frauddetection.risk.domain.RiskAssessment;
import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.repository.RiskAssessmentRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AlertModuleIT extends AbstractIntegrationTest {

    @Autowired
    private AlertService alertService;

    @Autowired
    private AlertQueryService alertQueryService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RiskAssessmentRepository riskAssessmentRepository;

    @Test
    void persistsUniqueAlertWithInitialHistoryAndSupportsBatchQueries() {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .email("alert.mod@example.test")
                .registeredLocation("Chennai")
                .build());

        UUID tx1Id = insertTransactionAndAssessment(
                customer.customerId(), (short) 45, RiskClassification.SUSPICIOUS, TransactionStatus.FLAGGED);
        UUID tx2Id = insertTransactionAndAssessment(
                customer.customerId(), (short) 80, RiskClassification.HIGH_RISK, TransactionStatus.BLOCKED);

        UUID assessment1Id = riskAssessmentRepository.findByTransactionId(tx1Id).orElseThrow().getId();
        UUID assessment2Id = riskAssessmentRepository.findByTransactionId(tx2Id).orElseThrow().getId();

        FraudAlert alert1 = alertService.createFor(
                tx1Id, customer.customerId(), assessment1Id, (short) 45, RiskClassification.SUSPICIOUS);
        FraudAlert alert2 = alertService.createFor(
                tx2Id, customer.customerId(), assessment2Id, (short) 80, RiskClassification.HIGH_RISK);

        assertThat(alert1.getSeverity()).isEqualTo(AlertSeverity.STANDARD);
        assertThat(alert2.getSeverity()).isEqualTo(AlertSeverity.URGENT);

        // Unique constraint on transaction_id
        assertThatThrownBy(() -> alertService.createFor(
                tx1Id, customer.customerId(), assessment1Id, (short) 45, RiskClassification.SUSPICIOUS))
                .isInstanceOf(DataIntegrityViolationException.class);

        List<InvestigationStatusHistory> history1 = alertQueryService.findStatusHistory(alert1.getId());
        assertThat(history1).hasSize(1);
        assertThat(history1.getFirst().getFromStatus()).isNull();
        assertThat(history1.getFirst().getToStatus()).isEqualTo(InvestigationStatus.UNDER_INVESTIGATION);
        assertThat(history1.getFirst().getChangedBy()).isNull();
        assertThat(history1.getFirst().getComment()).isEqualTo("Alert created by system");

        Map<UUID, AlertSummaryView> batch = alertQueryService.findByTransactionIds(List.of(tx1Id, tx2Id));
        assertThat(batch).hasSize(2);
        assertThat(batch.get(tx1Id).severity()).isEqualTo(AlertSeverity.STANDARD);
        assertThat(batch.get(tx2Id).severity()).isEqualTo(AlertSeverity.URGENT);
        assertThat(alertQueryService.countOpenByCustomerId(customer.customerId())).isEqualTo(2);
        assertThat(alertQueryService.countByInvestigationStatus(InvestigationStatus.UNDER_INVESTIGATION))
                .isGreaterThanOrEqualTo(2);
    }

    private UUID insertTransactionAndAssessment(
            UUID customerId,
            short score,
            RiskClassification classification,
            TransactionStatus status) {
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        transactionRepository.save(new Transaction(
                txId,
                customerId,
                new BigDecimal("35000.00"),
                "Test Merchant",
                TransactionType.CARD,
                "Mumbai",
                now,
                status,
                (int) score,
                com.frauddetection.transaction.domain.RiskClassification.valueOf(classification.name()),
                TransactionSource.MANUAL,
                now));

        riskAssessmentRepository.save(new RiskAssessment(
                UUID.randomUUID(),
                txId,
                score,
                score,
                classification,
                List.of(),
                "Test assessment",
                new AssessmentConfigSnapshot(
                        new AssessmentConfigSnapshot.RuleSetSnapshot(null, null, null, null, null),
                        new AssessmentConfigSnapshot.ThresholdsSnapshot(30, 60)),
                now));
        return txId;
    }
}
