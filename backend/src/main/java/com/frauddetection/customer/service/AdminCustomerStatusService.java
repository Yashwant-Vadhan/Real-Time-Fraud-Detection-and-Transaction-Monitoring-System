package com.frauddetection.customer.service;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.service.AuditService;
import com.frauddetection.auth.service.UserAccountStatusService;
import com.frauddetection.common.exception.ApiException;
import com.frauddetection.common.exception.ErrorCode;
import com.frauddetection.customer.domain.CustomerProfile;
import com.frauddetection.customer.dto.AdminCustomerListItem;
import com.frauddetection.customer.repository.CustomerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Enables or disables customer accounts, stops running simulations when disabled, and records audit logs (D15).
 */
@Service
public class AdminCustomerStatusService {

    private final CustomerProfileRepository customerProfileRepository;
    private final UserAccountStatusService userAccountStatusService;
    private final CustomerSimulationControlPort simulationControlPort;
    private final CustomerTransactionStatsPort transactionStatsPort;
    private final CustomerAlertCountPort alertCountPort;
    private final AuditService auditService;

    public AdminCustomerStatusService(
            CustomerProfileRepository customerProfileRepository,
            UserAccountStatusService userAccountStatusService,
            CustomerSimulationControlPort simulationControlPort,
            CustomerTransactionStatsPort transactionStatsPort,
            CustomerAlertCountPort alertCountPort,
            AuditService auditService) {
        this.customerProfileRepository = customerProfileRepository;
        this.userAccountStatusService = userAccountStatusService;
        this.simulationControlPort = simulationControlPort;
        this.transactionStatsPort = transactionStatsPort;
        this.alertCountPort = alertCountPort;
        this.auditService = auditService;
    }

    /**
     * Updates {@code enabled} for {@code customerId}, stops any active simulation if disabled, and audits the change.
     */
    @Transactional
    public AdminCustomerListItem updateStatus(
            UUID customerId,
            boolean enabled,
            UUID actorUserId,
            String actorEmail) {
        CustomerProfile profile = customerProfileRepository.findById(customerId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Customer not found."));

        UserAccountStatusService.StatusChange change =
                userAccountStatusService.updateEnabled(profile.getUserId(), enabled);

        if (!enabled) {
            simulationControlPort.stopIfRunning(customerId);
        }

        auditService.record(
                AuditAction.CUSTOMER_STATUS_CHANGED,
                actorUserId,
                actorEmail,
                "ADMIN",
                "CUSTOMER",
                customerId.toString(),
                Map.of(
                        "before", Map.of("enabled", change.beforeEnabled()),
                        "after", Map.of("enabled", change.afterEnabled())));

        Set<UUID> customerIds = Set.of(customerId);
        long txCount = transactionStatsPort.countByCustomerIds(customerIds).getOrDefault(customerId, 0L);
        long alertCount = alertCountPort.countByCustomerIds(customerIds).getOrDefault(customerId, 0L);

        return new AdminCustomerListItem(
                profile.getId(),
                change.name(),
                change.email(),
                profile.getRegisteredLocation(),
                change.afterEnabled(),
                profile.getCreatedAt(),
                txCount,
                alertCount);
    }
}
