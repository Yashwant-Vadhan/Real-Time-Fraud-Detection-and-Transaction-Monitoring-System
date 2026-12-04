package com.frauddetection.transaction.service;

import com.frauddetection.common.util.TextNormalizer;
import com.frauddetection.customer.service.CustomerService;
import com.frauddetection.risk.dto.RiskAssessmentView;
import com.frauddetection.risk.service.RiskAssessmentService;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.dto.ProcessTransactionCommand;
import com.frauddetection.transaction.dto.TransactionDetailResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Single-transaction screening pipeline orchestrator (DESIGN §3.1).
 */
@Service
public class TransactionProcessingService {

    private static final String BASELINE_ASSESSMENT_NOTE =
            "Baseline record (no fraud rules evaluated yet; Phase 2 stub).";

    private final CustomerService customerService;
    private final TransactionRepository transactionRepository;
    private final RiskEvaluator riskEvaluator;
    private final RiskAssessmentService riskAssessmentService;
    private final Clock clock;

    public TransactionProcessingService(
            CustomerService customerService,
            TransactionRepository transactionRepository,
            RiskEvaluator riskEvaluator,
            RiskAssessmentService riskAssessmentService,
            Clock clock) {
        this.customerService = customerService;
        this.transactionRepository = transactionRepository;
        this.riskEvaluator = riskEvaluator;
        this.riskAssessmentService = riskAssessmentService;
        this.clock = clock;
    }

    /**
     * Locks the customer profile, evaluates the candidate transaction, and persists transaction + assessment atomically.
     */
    @Transactional
    public TransactionDetailResponse process(ProcessTransactionCommand command) {
        customerService.lockForUpdate(command.customerId());

        Instant now = clock.instant();
        UUID transactionId = UUID.randomUUID();
        String merchantNormalized = TextNormalizer.normalize(command.merchantName());
        String locationNormalized = TextNormalizer.normalize(command.location());

        RiskEvaluator.EvaluationOutcome outcome = riskEvaluator.evaluate(new RiskEvaluator.EvaluationCommand(
                transactionId,
                command.customerId(),
                command.amount(),
                command.merchantName().trim(),
                merchantNormalized,
                command.transactionType(),
                command.location().trim(),
                locationNormalized,
                command.source(),
                now));

        Transaction transaction = transactionRepository.save(new Transaction(
                transactionId,
                command.customerId(),
                command.amount(),
                command.merchantName(),
                command.transactionType(),
                command.location(),
                now,
                outcome.status(),
                outcome.riskScore(),
                outcome.classification(),
                command.source(),
                now));

        RiskAssessmentView assessmentView = riskAssessmentService.recordAssessment(
                transaction.getId(),
                outcome.riskScore(),
                outcome.riskScore(),
                outcome.classification().name(),
                List.of(),
                BASELINE_ASSESSMENT_NOTE,
                null,
                now);

        return TransactionDetailResponse.forCustomer(transaction, assessmentView, outcome.alertId());
    }
}
