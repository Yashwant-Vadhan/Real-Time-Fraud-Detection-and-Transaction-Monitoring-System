package com.frauddetection.alert.controller;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.alert.dto.CustomerAlertDetailResponse;
import com.frauddetection.alert.dto.CustomerAlertListItem;
import com.frauddetection.alert.service.CustomerAlertQueryService;
import com.frauddetection.common.dto.PageResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer/alerts")
public class CustomerAlertController {

    private final CustomerAlertQueryService customerAlertQueryService;

    public CustomerAlertController(CustomerAlertQueryService customerAlertQueryService) {
        this.customerAlertQueryService = customerAlertQueryService;
    }

    @GetMapping
    public PageResponse<CustomerAlertListItem> listAlerts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) InvestigationStatus investigationStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return customerAlertQueryService.listForCustomer(userId, investigationStatus, page, size);
    }

    @GetMapping("/{alertId}")
    public CustomerAlertDetailResponse getAlertDetail(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID alertId) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return customerAlertQueryService.getDetailForCustomer(userId, alertId);
    }
}
