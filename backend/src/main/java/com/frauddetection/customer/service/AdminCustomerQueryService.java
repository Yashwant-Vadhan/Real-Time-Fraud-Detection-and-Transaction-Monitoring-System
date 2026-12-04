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
 * Admin customer directory, detail statistics, and per-customer transaction listing (DESIGN §10.5 D12–D14).
 * Uses batch service calls to {@link UserQueryService}, {@link TransactionQueryService}, and
 * {@link AlertQueryService} with zero per-row queries and zero cross-module joins (TECH_RULES §3.2 rule 8).
 */
@Service
public class AdminCustomerQueryService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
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
     * Lists customers with optional {@code q} (name/email) and {@code enabled} filters (D12).
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerListItem> listForAdmin(
            String q,
            Boolean enabled,
            int page,
            int size,
            String sort) {
        Pageable pageable = toPageable(page, size, sort);
        boolean hasFilter = (q != null && !q.isBlank()) || enabled != null;

        Page<CustomerProfile> profilePage;
        if (hasFilter) {
            List<UUID> matchingUserIds = userQueryService.findCustomerIdsByFilter(q, enabled);
            if (matchingUserIds.isEmpty()) {
                return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
            profilePage = customerProfileRepository.findByUserIdIn(matchingUserIds, pageable);
        } else {
            profilePage = customerProfileRepository.findAll(pageable);
        }

        List<CustomerProfile> profiles = profilePage.getContent();
        if (profiles.isEmpty()) {
            return new PageResponse<>(
                    List.of(),
                    profilePage.getNumber(),
                    profilePage.getSize(),
                    profilePage.getTotalElements(),
                    profilePage.getTotalPages());
        }

        Set<UUID> userIds = profiles.stream().map(CustomerProfile::getUserId).collect(Collectors.toSet());
        Set<UUID> customerIds = profiles.stream().map(CustomerProfile::getId).collect(Collectors.toSet());

        Map<UUID, UserQueryService.UserAccountView> usersById = userQueryService.findAccountViewsByIds(userIds);
        Map<UUID, Long> txCountsByCustomerId = transactionQueryService.countByCustomerIds(customerIds);
        Map<UUID, Long> alertCountsByCustomerId = alertQueryService.countByCustomerIds(customerIds);

        List<AdminCustomerListItem> items = profiles.stream()
                .map(profile -> {
                    UserQueryService.UserAccountView user = usersById.get(profile.getUserId());
                    String name = user != null ? user.name() : "";
                    String email = user != null ? user.email() : "";
                    boolean isEnabled = user != null && user.enabled();
                    long txCount = txCountsByCustomerId.getOrDefault(profile.getId(), 0L);
                    long alertCount = alertCountsByCustomerId.getOrDefault(profile.getId(), 0L);
                    return new AdminCustomerListItem(
                            profile.getId(),
                            name,
                            email,
                            profile.getRegisteredLocation(),
                            isEnabled,
                            profile.getCreatedAt(),
                            txCount,
                            alertCount);
                })
                .toList();

        return new PageResponse<>(
                items,
                profilePage.getNumber(),
                profilePage.getSize(),
                profilePage.getTotalElements(),
                profilePage.getTotalPages());
    }

    /**
     * Returns full admin customer detail with classification, status, and approved total statistics (D13).
     */
    @Transactional(readOnly = true)
    public AdminCustomerDetailResponse getDetailForAdmin(UUID customerId) {
        CustomerProfile profile = customerProfileRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer not found."));
        UserQueryService.UserAccountView user = userQueryService.findAccountViewsByIds(Set.of(profile.getUserId()))
                .get(profile.getUserId());
        if (user == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "Customer user account not found.");
        }

        TransactionQueryService.CustomerTransactionStatsView stats =
                transactionQueryService.getCustomerStatistics(customerId);
        long alertCount = alertQueryService.countByCustomerIds(Set.of(customerId))
                .getOrDefault(customerId, 0L);

        return new AdminCustomerDetailResponse(
                profile.getId(),
                user.name(),
                user.email(),
                profile.getRegisteredLocation(),
                user.enabled(),
                profile.getCreatedAt(),
                stats.totalTransactions(),
                alertCount,
                user.lastLoginAt(),
                new AdminCustomerDetailResponse.Stats(
                        new AdminCustomerDetailResponse.ByClassification(
                                stats.normalCount(),
                                stats.suspiciousCount(),
                                stats.highRiskCount()),
                        new AdminCustomerDetailResponse.ByStatus(
                                stats.approvedCount(),
                                stats.flaggedCount(),
                                stats.blockedCount()),
                        stats.totalApprovedAmount()));
    }

    /**
     * Lists transactions for {@code customerId} with the same filters as C3 (D14).
     */
    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> listTransactionsForAdmin(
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
            if ("asc".equals(dirToken)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equals(dirToken)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new ApiException(
                        ErrorCode.VALIDATION_ERROR,
                        "Unsupported sort direction '" + parts[1].trim() + "'. Allowed: asc, desc.");
            }
        }
        return Sort.by(direction, field);
    }
}
