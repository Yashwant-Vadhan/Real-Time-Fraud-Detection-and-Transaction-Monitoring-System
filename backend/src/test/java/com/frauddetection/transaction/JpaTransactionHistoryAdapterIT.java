package com.frauddetection.transaction;

import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.fraud.domain.HistoryEntry;
import com.frauddetection.fraud.domain.TransactionHistoryPort;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JpaTransactionHistoryAdapterIT extends AbstractIntegrationTest {

    @Autowired
    private TransactionHistoryPort historyPort;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private CustomerQueryService customerQueryService;

    @Test
    void allSixPortMethodsRespectInclusiveWindowBoundaryStatusFiltersLimitsAndCustomerIsolation() {
        RegisterResponse userA = registrationService.register(
                new RegisterRequest("Alice A", "alice.hist@example.com", "Secret123", "Chennai"));
        RegisterResponse userB = registrationService.register(
                new RegisterRequest("Bob B", "bob.hist@example.com", "Secret123", "Mumbai"));
        UUID custA = customerQueryService.findCustomerIdByUserId(userA.id()).orElseThrow();
        UUID custB = customerQueryService.findCustomerIdByUserId(userB.id()).orElseThrow();

        Instant since = Instant.parse("2026-12-04T08:00:00.000Z");

        // 1 ms before window -> must be excluded from every query
        saveTxn(custA, "9999.00", "Old Shop", "Dubai", since.minusMillis(1), TransactionStatus.APPROVED);

        // Exactly at inclusive boundary -> must be included
        saveTxn(custA, "100.00", "  Cafe   One ", "Chennai", since, TransactionStatus.APPROVED);
        saveTxn(custA, "400.00", "Book Store", "Bengaluru", since.plusSeconds(60), TransactionStatus.APPROVED);
        saveTxn(custA, "250.00", "Fuel Stop", "Chennai", since.plusSeconds(120), TransactionStatus.APPROVED);

        // Non-approved inside window -> included in all-status queries, excluded from approved-only queries
        saveTxn(custA, "50000.00", "Jewel Palace", "London", since.plusSeconds(180), TransactionStatus.FLAGGED);
        saveTxn(custA, "75000.00", "Luxury Hub", "Singapore", since.plusSeconds(240), TransactionStatus.BLOCKED);

        // Another customer -> must never leak into custA queries
        saveTxn(custB, "88888.00", "Other Store", "New York", since.plusSeconds(300), TransactionStatus.APPROVED);

        // 1. countSince (all statuses, inclusive)
        assertThat(historyPort.countSince(custA, since)).isEqualTo(5);

        // 2. entriesSince (all statuses, newest first, normalized merchant)
        List<HistoryEntry> entries = historyPort.entriesSince(custA, since);
        assertThat(entries).hasSize(5);
        assertThat(entries.get(0).merchantNormalized()).isEqualTo("luxury hub");
        assertThat(entries.get(4).merchantNormalized()).isEqualTo("cafe one");
        assertThat(entries.get(4).timestamp()).isEqualTo(since);

        // 3. approvedAmounts (approved only, newest first, bounded by limit)
        assertThat(historyPort.approvedAmounts(custA, since, 2))
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("250.00"), new BigDecimal("400.00"));
        assertThat(historyPort.approvedAmounts(custA, since, 10))
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("250.00"), new BigDecimal("400.00"), new BigDecimal("100.00"));
        assertThat(historyPort.approvedAmounts(custA, since, 0)).isEmpty();

        // 4. maxApprovedAmount (approved only -> 400.00, ignores 75000 BLOCKED and 9999 before window)
        assertThat(historyPort.maxApprovedAmount(custA, since))
                .get()
                .usingComparator(BigDecimal::compareTo)
                .isEqualTo(new BigDecimal("400.00"));

        // 5. countApproved (approved only -> 3)
        assertThat(historyPort.countApproved(custA, since)).isEqualTo(3);

        // 6. approvedLocations (distinct normalized approved locations -> chennai, bengaluru)
        Set<String> locations = historyPort.approvedLocations(custA, since);
        assertThat(locations).containsExactlyInAnyOrder("chennai", "bengaluru");
    }

    private void saveTxn(
            UUID customerId,
            String amount,
            String merchant,
            String location,
            Instant timestamp,
            TransactionStatus status) {
        RiskClassification classification = switch (status) {
            case APPROVED -> RiskClassification.NORMAL;
            case FLAGGED -> RiskClassification.SUSPICIOUS;
            case BLOCKED -> RiskClassification.HIGH_RISK;
        };
        int score = switch (status) {
            case APPROVED -> 0;
            case FLAGGED -> 35;
            case BLOCKED -> 75;
        };
        transactionRepository.save(new Transaction(
                UUID.randomUUID(),
                customerId,
                new BigDecimal(amount),
                merchant,
                TransactionType.UPI,
                location,
                timestamp,
                status,
                score,
                classification,
                TransactionSource.MANUAL,
                timestamp));
    }
}
