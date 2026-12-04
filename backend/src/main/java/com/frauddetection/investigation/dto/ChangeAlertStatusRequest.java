package com.frauddetection.investigation.dto;

import com.frauddetection.alert.domain.InvestigationStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeAlertStatusRequest(
        @NotNull(message = "Status is required")
        InvestigationStatus status,
        String findings,
        String reason
) {
}
