package com.frauddetection.investigation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.frauddetection.transaction.dto.TransactionDetailResponse;

import java.util.List;

public record AdminAlertDetailResponse(
        AdminAlertListItem alert,
        TransactionDetailResponse transaction,
        CustomerPanelView customer,
        List<InvestigationNoteView> notes,
        List<InvestigationStatusHistoryView> statusHistory,
        @JsonProperty("case") FraudCaseSummaryView fraudCase
) {
}
