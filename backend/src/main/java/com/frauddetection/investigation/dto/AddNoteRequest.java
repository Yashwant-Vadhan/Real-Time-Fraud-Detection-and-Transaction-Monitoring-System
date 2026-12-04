package com.frauddetection.investigation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddNoteRequest(
        @NotBlank(message = "Note is required")
        @Size(min = 1, max = 2000, message = "Note must be between 1 and 2000 characters")
        String note
) {
}
