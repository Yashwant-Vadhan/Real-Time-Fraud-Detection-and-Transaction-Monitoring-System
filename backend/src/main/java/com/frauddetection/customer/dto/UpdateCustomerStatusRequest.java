package com.frauddetection.customer.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request body for toggling a customer's enabled status (DESIGN §10.5 D15).
 */
public record UpdateCustomerStatusRequest(
        @NotNull(message = "enabled is required.")
        Boolean enabled
) {
}
