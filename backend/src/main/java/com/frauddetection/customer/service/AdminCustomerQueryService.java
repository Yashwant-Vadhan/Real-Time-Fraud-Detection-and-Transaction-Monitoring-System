package com.frauddetection.customer.service;

import com.frauddetection.alert.service.AlertQueryService;
import com.frauddetection.auth.service.UserQueryService;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse.ClassificationStats;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse.CustomerStats;
import com.frauddetection.customer.dto.AdminCustomerDetailResponse.StatusStats;
import com.frauddetection.customer.dto.AdminCustomerResponse;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import com.frauddetection.transaction.domain.RiskClassification;
import com.frauddetection.transaction.domain.TransactionStatus;
import com.frauddetection.transaction.domain.TransactionType;
import com.frauddetection.transaction.dto.TransactionResponse;
import com.frauddetection.transaction.service.TransactionQueryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Admin read-only customer query service (DESIGN §10.5 D12–D14).
 * Resolves user metadata and transaction/alert counts strictly via batch service calls
 * to the owning modules with no cross-module joins (TECH_RULES §3.2 rule 8).
 */
@Service
public class AdminCustomerQueryService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_SORT_FIELD = "createdAt";
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "registeredLocation");

    private final CustomerProfileRepository customerProfileRepository;
    private final UserQueryService userQueryService;
    private final TransactionQueryService transactionQueryService;
    private final AlertQueryService alertQueryService;

    public AdminCustomerQueryService(
            CustomerProfileRepository customerProfileRepository,
            UserQueryService userQueryService,
            TransactionQueryService transactionQueryService,
            AlertQueryService alertQueryService) {
        this.customerProfileRepository = customerProfileRepository;
        this.userQueryService = userQueryService;
        this.transactionQueryService = transactionQueryService;
        this.alertQueryService = alertQueryService;
    }

    /**
     * Lists customers with optional search, enabled filter, pagination (max 100), and whitelisted sorting.
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerResponse> listCustomers(
            String q,
            Boolean enabled,
            int page,
            int size,
            String sort) {
        Pageable pageable = toPageable(page, size, sort);
        Page<CustomerProfile> profilePage = loadProfilePage(q, enabled, pageable);
        if (profilePage.isEmpty()) {
            return new PageResponse<>(
                    List.of(),
                    profilePage.getNumber(),
                    profilePage.getSize(),
                    profilePage.getTotalElements(),
                    profilePage.getTotalPages());
        }

        List<AdminCustomerResponse> items = mapWithBatchCounts(profilePage.getContent());
        return new PageResponse<>(
                items,
                profilePage.getNumber(),
                profilePage.getSize(),
                profilePage.getTotalElements(),
                profilePage.getTotalPages());
    }

    /**
     * Returns detailed customer profile, last login timestamp, and transaction statistics.
     */
    @Transactional(readOnly = true)
    public AdminCustomerDetailResponse getCustomerDetail(UUID customerId) {
        CustomerProfile profile = customerProfileRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer not found."));
        UserQueryService.UserDetailView user = userQueryService.findDetailById(profile.getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer user account not found."));

        long txCount = transactionQueryService.countByCustomerId(customerId);
        long alertCount = alertQueryService.countByCustomerId(customerId);
        TransactionQueryService.CustomerTransactionStatsView rawStats =
                transactionQueryService.getCustomerStats(customerId);

        CustomerStats stats = new CustomerStats(
                new ClassificationStats(
                        rawStats.byClassification().normal(),
                        rawStats.byClassification().suspicious(),
                        rawStats.byClassification().highRisk()),
                new StatusStats(
                        rawStats.byStatus().approved(),
                        rawStats.byStatus().flagged(),
                        rawStats.byStatus().blocked()),
                rawStats.totalApprovedAmount());

        return new AdminCustomerDetailResponse(
                profile.getId(),
                user.name(),
                user.email(),
                profile.getRegisteredLocation(),
                user.enabled(),
                profile.getCreatedAt(),
                txCount,
                alertCount,
                user.lastLoginAt(),
                stats);
    }

    /**
     * Lists transactions for a specific customer using the same filters and sorting as C3.
     */
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> listCustomerTransactions(
            UUID customerId,
            TransactionStatus status,
            RiskClassification riskClassification,
            TransactionType transactionType,
            Instant from,
            Instant to,
            int page,
            int size,
            String sort) {
        if (!customerProfileRepository.existsById(customerId)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Customer not found.");
        }
        return transactionQueryService.listForCustomer(
                customerId, status, riskClassification, transactionType, from, to, page, size, sort);
    }

    private Page<CustomerProfile> loadProfilePage(String q, Boolean enabled, Pageable pageable) {
        boolean hasQuery = q != null && !q.isBlank();
        if (!hasQuery && enabled == null) {
            return customerProfileRepository.findAll(pageable);
        }
        Set<UUID> matchingUserIds = userQueryService.findCustomerUserIds(q, enabled);
        if (matchingUserIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return customerProfileRepository.findByUserIdIn(matchingUserIds, pageable);
    }

    private List<AdminCustomerResponse> mapWithBatchCounts(List<CustomerProfile> profiles) {
        Set<UUID> userIds = profiles.stream()
                .map(CustomerProfile::getUserId)
                .collect(Collectors.toSet());
        Set<UUID> customerIds = profiles.stream()
                .map(CustomerProfile::getId)
                .collect(Collectors.toSet());

        Map<UUID, UserQueryService.UserSummaryView> usersById = userQueryService.findSummariesByIds(userIds);
        Map<UUID, Long> txCounts = transactionQueryService.countByCustomerIds(customerIds);
        Map<UUID, Long> alertCounts = alertQueryService.countByCustomerIds(customerIds);

        return profiles.stream()
                .map(profile -> toAdminCustomerResponse(profile, usersById, txCounts, alertCounts))
                .toList();
    }

    private static AdminCustomerResponse toAdminCustomerResponse(
            CustomerProfile profile,
            Map<UUID, UserQueryService.UserSummaryView> usersById,
            Map<UUID, Long> txCounts,
            Map<UUID, Long> alertCounts) {
        UserQueryService.UserSummaryView user = usersById.get(profile.getUserId());
        String name = user != null ? user.name() : "";
        String email = user != null ? user.email() : "";
        boolean enabled = user != null && user.enabled();
        return new AdminCustomerResponse(
                profile.getId(),
                name,
                email,
                profile.getRegisteredLocation(),
                enabled,
                profile.getCreatedAt(),
                txCounts.getOrDefault(profile.getId(), 0L),
                alertCounts.getOrDefault(profile.getId(), 0L));
    }

    private static Pageable toPageable(int page, int size, String sortParam) {
        if (page < 0) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Page index must be 0 or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        return PageRequest.of(page, size, parseSort(sortParam));
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Direction.DESC, DEFAULT_SORT_FIELD);
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Invalid sort format. Expected field,asc|desc.");
        }
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new ApiException(
                    ErrorCode.VALIDATION_ERROR,
                    "Unsupported sort field '" + field + "'. Allowed: createdAt, registeredLocation.");
        }
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2 && !parts[1].isBlank()) {
            String dirToken = parts[1].trim().toLowerCase(Locale.ROOT);
            direction = switch (dirToken) {
                case "asc" -> Sort.Direction.ASC;
                case "desc" -> Sort.Direction.DESC;
                default -> throw new ApiException(
                        ErrorCode.VALIDATION_ERROR,
                        "Unsupported sort direction '" + parts[1].trim() + "'. Allowed: asc, desc.");
            };
        }
        return Sort.by(direction, field);
    }
}
