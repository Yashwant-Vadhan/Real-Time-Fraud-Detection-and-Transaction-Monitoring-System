package com.frauddetection.investigation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.frauddetection.transaction.dto.TransactionDetailResponse;

import java.util.List;

public record FraudCaseDetailResponse(
        @JsonProperty("case") FraudCaseSummaryView fraudCase,
        AdminAlertListItem alert,
        TransactionDetailResponse transaction,
        List<InvestigationNoteView> notes,
        List<InvestigationStatusHistoryView> statusHistory
) {
}
