package com.frauddetection.analytics.controller;

import com.frauddetection.analytics.dto.CustomerOverviewResponse;
import com.frauddetection.analytics.service.CustomerOverviewService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer dashboard overview endpoint (DESIGN §10.4 C2).
 */
@RestController
@RequestMapping("/api/v1/customer/overview")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerOverviewController {

    private final CustomerOverviewService customerOverviewService;

    public CustomerOverviewController(CustomerOverviewService customerOverviewService) {
        this.customerOverviewService = customerOverviewService;
    }

    @GetMapping
    public CustomerOverviewResponse getOverview() {
        return customerOverviewService.getCurrentOverview();
    }
}
