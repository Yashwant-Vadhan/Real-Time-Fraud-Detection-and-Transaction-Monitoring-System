package com.frauddetection.customer.service;

import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse;
import com.frauddetection.customer.dto.AdminCustomerResponse;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCustomerQueryServiceTest {

    @Mock
    private CustomerProfileRepository customerProfileRepository;
    @Mock
    private UserQueryService userQueryService;
    @Mock
    private TransactionQueryService transactionQueryService;
    @Mock
    private AlertQueryService alertQueryService;

    @InjectMocks
    private AdminCustomerQueryService service;

    @Test
    void listCustomersUsesBatchServiceCallsOncePerPage() {
        Instant now = Instant.parse("2026-12-04T10:00:00Z");
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        UUID c1 = UUID.randomUUID();
        UUID c2 = UUID.randomUUID();
        CustomerProfile p1 = new CustomerProfile(c1, u1, "Bengaluru", now);
        CustomerProfile p2 = new CustomerProfile(c2, u2, "Mumbai", now);

        when(customerProfileRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2)));
        when(userQueryService.findSummariesByIds(Set.of(u1, u2)))
                .thenReturn(Map.of(
                        u1, new UserQueryService.UserSummaryView(u1, "Asha", "asha@example.com", "CUSTOMER", true),
                        u2, new UserQueryService.UserSummaryView(u2, "Ravi", "ravi@example.com", "CUSTOMER", false)));
        when(transactionQueryService.countByCustomerIds(Set.of(c1, c2)))
                .thenReturn(Map.of(c1, 5L));
        when(alertQueryService.countByCustomerIds(Set.of(c1, c2)))
                .thenReturn(Map.of(c1, 2L, c2, 1L));

        PageResponse<AdminCustomerResponse> page = service.listCustomers(null, null, 0, 20, "createdAt,desc");

        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).transactionCount()).isEqualTo(5L);
        assertThat(page.content().get(0).alertCount()).isEqualTo(2L);
        assertThat(page.content().get(1).transactionCount()).isZero();
        assertThat(page.content().get(1).alertCount()).isEqualTo(1L);

        verify(transactionQueryService, times(1)).countByCustomerIds(Set.of(c1, c2));
        verify(alertQueryService, times(1)).countByCustomerIds(Set.of(c1, c2));
        verify(transactionQueryService, never()).countByCustomerId(any());
        verify(alertQueryService, never()).countByCustomerId(any());
    }

    @Test
    void listCustomersReturnsEmptyWhenFilterMatchesNoUsers() {
        when(userQueryService.findCustomerUserIds("nobody", true)).thenReturn(Set.of());

        PageResponse<AdminCustomerResponse> page = service.listCustomers("nobody", true, 0, 20, "createdAt,desc");

        assertThat(page.content()).isEmpty();
        assertThat(page.totalElements()).isZero();
        verify(customerProfileRepository, never()).findByUserIdIn(any(), any(Pageable.class));
        verify(transactionQueryService, never()).countByCustomerIds(any());
    }

    @Test
    void listCustomersRejectsInvalidPageSizeAndUnsupportedSortField() {
        assertThatThrownBy(() -> service.listCustomers(null, null, 0, 101, "createdAt,desc"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.listCustomers(null, null, 0, 20, "name,asc"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void getCustomerDetailReturnsStatsAndThrowsNotFoundWhenMissing() {
        UUID customerId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-04T10:00:00Z");
        Instant lastLogin = Instant.parse("2026-12-04T12:00:00Z");

        when(customerProfileRepository.findById(customerId))
                .thenReturn(Optional.of(new CustomerProfile(customerId, userId, "Chennai", now)));
        when(userQueryService.findDetailById(userId))
                .thenReturn(Optional.of(new UserQueryService.UserDetailView(
                        userId, "Priya", "priya@example.com", "CUSTOMER", true, lastLogin)));
        when(transactionQueryService.countByCustomerId(customerId)).thenReturn(4L);
        when(alertQueryService.countByCustomerId(customerId)).thenReturn(2L);
        when(transactionQueryService.getCustomerStats(customerId))
                .thenReturn(new TransactionQueryService.CustomerTransactionStatsView(
                        new TransactionQueryService.ClassificationCounts(2L, 1L, 1L),
                        new TransactionQueryService.StatusCounts(2L, 1L, 1L),
                        new BigDecimal("1500.00")));

        AdminCustomerDetailResponse detail = service.getCustomerDetail(customerId);

        assertThat(detail.id()).isEqualTo(customerId);
        assertThat(detail.lastLoginAt()).isEqualTo(lastLogin);
        assertThat(detail.transactionCount()).isEqualTo(4L);
        assertThat(detail.alertCount()).isEqualTo(2L);
        assertThat(detail.stats().byClassification().normal()).isEqualTo(2L);
        assertThat(detail.stats().byStatus().blocked()).isEqualTo(1L);
        assertThat(detail.stats().totalApprovedAmount()).isEqualByComparingTo("1500.00");

        UUID missingId = UUID.randomUUID();
        when(customerProfileRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCustomerDetail(missingId))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
