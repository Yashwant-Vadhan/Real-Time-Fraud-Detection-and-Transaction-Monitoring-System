package com.frauddetection.transaction.service;

import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.customer.service.CustomerQueryService;
import com.frauddetection.risk.service.RiskAssessmentQueryService;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.Transaction;
import com.frauddetection.transaction.domain.TransactionSource;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminTransactionQueryServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private CustomerQueryService customerQueryService;

    @Mock
    private RiskAssessmentQueryService riskAssessmentQueryService;

    @InjectMocks
    private AdminTransactionQueryService service;

    @Test
    @SuppressWarnings("unchecked")
    void resolvesSearchCustomerIdsWithLimit200AndBatchFetchesNamesOncePerPage() {
        UUID customer1 = UUID.randomUUID();
        UUID customer2 = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-04T09:00:00Z");

        Transaction tx1 = new Transaction(
                UUID.randomUUID(), customer1, new BigDecimal("500.00"), "Grocery Mart",
                TransactionType.UPI, "Chennai", now, TransactionStatus.APPROVED, 0,
                RiskClassification.NORMAL, TransactionSource.MANUAL, now);
        Transaction tx2 = new Transaction(
                UUID.randomUUID(), customer2, new BigDecimal("1500.00"), "Coffee Corner",
                TransactionType.CARD, "Mumbai", now.plusSeconds(30), TransactionStatus.FLAGGED, 40,
                RiskClassification.SUSPICIOUS, TransactionSource.MANUAL, now.plusSeconds(30));

        when(customerQueryService.findIdsByNameOrEmail("asha", 200)).thenReturn(Set.of(customer1));
        when(transactionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(tx1, tx2)));
        when(customerQueryService.findNamesByIds(Set.of(customer1, customer2)))
                .thenReturn(Map.of(customer1, "Asha R", customer2, "Ravi K"));

        PageResponse<TransactionResponse> page = service.searchForAdmin(
                "asha", null, null, null, null, null, null, 0, 20, "transactionTimestamp,desc");

        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).customerName()).isEqualTo("Asha R");
        assertThat(page.content().get(1).customerName()).isEqualTo("Ravi K");
        verify(customerQueryService).findIdsByNameOrEmail("asha", 200);
        verify(customerQueryService).findNamesByIds(Set.of(customer1, customer2));
    }
}
