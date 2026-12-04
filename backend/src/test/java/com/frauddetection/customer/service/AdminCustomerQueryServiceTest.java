package com.frauddetection.customer.service;

import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse;
import com.frauddetection.customer.dto.AdminCustomerListItem;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCustomerQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-04T10:00:00Z");

    @Mock
    private CustomerProfileRepository customerProfileRepository;

    @Mock
    private UserQueryService userQueryService;

    @Mock
    private TransactionQueryService transactionQueryService;

    @Mock
    private AlertQueryService alertQueryService;

    private AdminCustomerQueryService service;

    @BeforeEach
    void setUp() {
        service = new AdminCustomerQueryService(
                customerProfileRepository,
                userQueryService,
                transactionQueryService,
                alertQueryService);
    }

    @Test
    void listForAdminUsesSingleBatchCallPerOwningModule() {
        UUID user1 = UUID.randomUUID();
        UUID user2 = UUID.randomUUID();
        UUID cust1 = UUID.randomUUID();
        UUID cust2 = UUID.randomUUID();

        CustomerProfile p1 = new CustomerProfile(cust1, user1, "Chennai", NOW);
        CustomerProfile p2 = new CustomerProfile(cust2, user2, "Mumbai", NOW);

        when(customerProfileRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2)));
        when(userQueryService.findAccountViewsByIds(Set.of(user1, user2))).thenReturn(Map.of(
                user1, new UserQueryService.UserAccountView(user1, "Asha", "asha@example.test", true, NOW, NOW),
                user2, new UserQueryService.UserAccountView(user2, "Vikram", "vikram@example.test", false, null, NOW)));
        when(transactionQueryService.countByCustomerIds(Set.of(cust1, cust2)))
                .thenReturn(Map.of(cust1, 12L));
        when(alertQueryService.countByCustomerIds(Set.of(cust1, cust2)))
                .thenReturn(Map.of(cust1, 3L, cust2, 1L));

        PageResponse<AdminCustomerListItem> page = service.listForAdmin(null, null, 0, 20, "createdAt,desc");

        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).transactionCount()).isEqualTo(12L);
        assertThat(page.content().get(0).alertCount()).isEqualTo(3L);
        assertThat(page.content().get(1).transactionCount()).isZero();
        assertThat(page.content().get(1).alertCount()).isEqualTo(1L);
        assertThat(page.content().get(1).enabled()).isFalse();

        verify(userQueryService).findAccountViewsByIds(Set.of(user1, user2));
        verify(transactionQueryService).countByCustomerIds(Set.of(cust1, cust2));
        verify(alertQueryService).countByCustomerIds(Set.of(cust1, cust2));
    }

    @Test
    void listForAdminReturnsEmptyPageWithoutBatchCallsWhenFilterMatchesNoUsers() {
        when(userQueryService.findCustomerIdsByFilter("nobody", true)).thenReturn(List.of());

        PageResponse<AdminCustomerListItem> page = service.listForAdmin("nobody", true, 0, 20, "createdAt,desc");

        assertThat(page.content()).isEmpty();
        assertThat(page.totalElements()).isZero();
        verifyNoInteractions(customerProfileRepository, transactionQueryService, alertQueryService);
    }

    @Test
    void getDetailForAdminAssemblesStatsAndThrowsNotFoundWhenMissing() {
        UUID customerId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        CustomerProfile profile = new CustomerProfile(customerId, userId, "Delhi", NOW);

        when(customerProfileRepository.findById(customerId)).thenReturn(Optional.of(profile));
        when(userQueryService.findAccountViewsByIds(Set.of(userId))).thenReturn(Map.of(
                userId, new UserQueryService.UserAccountView(
                        userId, "Meera", "meera@example.test", true, NOW.minusSeconds(60), NOW)));
        when(transactionQueryService.getCustomerStatistics(customerId)).thenReturn(
                new TransactionQueryService.CustomerTransactionStatsView(
                        7L, 4L, 2L, 1L, 4L, 2L, 1L, new BigDecimal("18500.50")));
        when(alertQueryService.countByCustomerIds(Set.of(customerId))).thenReturn(Map.of(customerId, 3L));

        AdminCustomerDetailResponse detail = service.getDetailForAdmin(customerId);

        assertThat(detail.id()).isEqualTo(customerId);
        assertThat(detail.name()).isEqualTo("Meera");
        assertThat(detail.transactionCount()).isEqualTo(7L);
        assertThat(detail.alertCount()).isEqualTo(3L);
        assertThat(detail.lastLoginAt()).isEqualTo(NOW.minusSeconds(60));
        assertThat(detail.stats().byClassification().normal()).isEqualTo(4L);
        assertThat(detail.stats().byClassification().suspicious()).isEqualTo(2L);
        assertThat(detail.stats().byClassification().highRisk()).isEqualTo(1L);
        assertThat(detail.stats().byStatus().approved()).isEqualTo(4L);
        assertThat(detail.stats().byStatus().flagged()).isEqualTo(2L);
        assertThat(detail.stats().byStatus().blocked()).isEqualTo(1L);
        assertThat(detail.stats().totalApprovedAmount()).isEqualByComparingTo("18500.50");

        UUID missingId = UUID.randomUUID();
        when(customerProfileRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getDetailForAdmin(missingId))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void listTransactionsForAdminValidatesExistenceAndDelegatesToTransactionQueryService() {
        UUID customerId = UUID.randomUUID();
        when(customerProfileRepository.existsById(customerId)).thenReturn(true);
        PageResponse<TransactionResponse> expected = new PageResponse<>(List.of(), 0, 20, 0, 0);
        when(transactionQueryService.listForCustomer(
                eq(customerId), eq(TransactionStatus.FLAGGED), eq(null), eq(null), eq(null), eq(null),
                eq(0), eq(20), eq("transactionTimestamp,desc")))
                .thenReturn(expected);

        PageResponse<TransactionResponse> actual = service.listTransactionsForAdmin(
                customerId, TransactionStatus.FLAGGED, null, null, null, null, 0, 20, "transactionTimestamp,desc");
        assertThat(actual).isSameAs(expected);

        UUID missingId = UUID.randomUUID();
        when(customerProfileRepository.existsById(missingId)).thenReturn(false);
        assertThatThrownBy(() -> service.listTransactionsForAdmin(
                missingId, null, null, null, null, null, 0, 20, "transactionTimestamp,desc"))
                .isInstanceOf(ApiException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
