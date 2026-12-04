package com.frauddetection.transaction;

import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionRepositoryIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private CustomerQueryService customerQueryService;

    @Test
    void persistsAllDesignFieldsAndSupportsIndexQueries() {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Meera S", "meera.txn@example.com", "Secret123", "Chennai"));
        UUID customerId = customerQueryService.findCustomerIdByUserId(user.id()).orElseThrow();

        Instant t1 = Instant.parse("2026-12-04T08:00:00Z");
        Instant t2 = Instant.parse("2026-12-04T08:05:00Z");

        Transaction approved = new Transaction(
                UUID.randomUUID(),
                customerId,
                new BigDecimal("1250.5"),
                "  Jewel   Palace ",
                TransactionType.CARD,
                "  Chennai  ",
                t1,
                TransactionStatus.APPROVED,
                10,
                RiskClassification.NORMAL,
                TransactionSource.MANUAL,
                t1);
        Transaction flagged = new Transaction(
                UUID.randomUUID(),
                customerId,
                new BigDecimal("45000.00"),
                "Electronics   Hub",
                TransactionType.UPI,
                "Dubai",
                t2,
                TransactionStatus.FLAGGED,
                45,
                RiskClassification.SUSPICIOUS,
                TransactionSource.AUTO_SIMULATION,
                t2);

        transactionRepository.save(approved);
        transactionRepository.save(flagged);

        Transaction loaded = transactionRepository.findByIdAndCustomerId(approved.getId(), customerId).orElseThrow();
        assertThat(loaded.getAmount()).isEqualByComparingTo("1250.50");
        assertThat(loaded.getMerchantName()).isEqualTo("Jewel   Palace");
        assertThat(loaded.getMerchantNormalized()).isEqualTo("jewel palace");
        assertThat(loaded.getLocationNormalized()).isEqualTo("chennai");
        assertThat(loaded.getRiskScore()).isEqualTo(10);
        assertThat(loaded.getRiskClassification()).isEqualTo(RiskClassification.NORMAL);
        assertThat(loaded.getSource()).isEqualTo(TransactionSource.MANUAL);

        assertThat(transactionRepository.countByCustomerIdAndSourceNot(customerId, TransactionSource.MANUAL))
                .isEqualTo(1);
        assertThat(transactionRepository.findMaxAmountByCustomerIdAndStatusSince(
                customerId, TransactionStatus.APPROVED, t1.minusSeconds(60)))
                .contains(new BigDecimal("1250.50"));
        assertThat(transactionRepository.findDistinctLocationsByCustomerIdAndStatusSince(
                customerId, TransactionStatus.APPROVED, t1.minusSeconds(60)))
                .containsExactly("chennai");
    }
}
