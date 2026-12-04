package com.frauddetection.notification.controller;

import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.customer.service.CurrentCustomerProvider;
import com.frauddetection.notification.dto.NotificationResponse;
import com.frauddetection.notification.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Customer notification endpoints (DESIGN §10.4 C8-C10).
 */
@RestController
@RequestMapping("/api/v1/customer/notifications")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerNotificationController {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationService notificationService;
    private final CurrentCustomerProvider currentCustomerProvider;

    public CustomerNotificationController(
            NotificationService notificationService,
            CurrentCustomerProvider currentCustomerProvider) {
        this.notificationService = notificationService;
        this.currentCustomerProvider = currentCustomerProvider;
    }

    @GetMapping
    public PageResponse<NotificationResponse> listNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        Page<NotificationResponse> results = notificationService
                .listForCustomer(customerId, unreadOnly, pageable)
                .map(NotificationResponse::from);
        return PageResponse.from(results);
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAsRead(@PathVariable UUID id) {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        notificationService.markAsRead(id, customerId);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllAsRead() {
        UUID customerId = currentCustomerProvider.getCurrentCustomerId();
        notificationService.markAllAsRead(customerId);
    }
}
