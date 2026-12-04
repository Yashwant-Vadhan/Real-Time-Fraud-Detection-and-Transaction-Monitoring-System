package com.frauddetection.investigation.controller;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.investigation.dto.FraudCaseDetailResponse;
import com.frauddetection.investigation.dto.FraudCaseListItem;
import com.frauddetection.investigation.service.FraudCaseService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/fraud-cases")
public class AdminFraudCaseController {

    private final FraudCaseService fraudCaseService;

    public AdminFraudCaseController(FraudCaseService fraudCaseService) {
        this.fraudCaseService = fraudCaseService;
    }

    @GetMapping
    public PageResponse<FraudCaseListItem> listCases(
            @RequestParam(required = false) InvestigationStatus status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return fraudCaseService.listCases(status, from, to, page, size);
    }

    @GetMapping("/{caseId}")
    public FraudCaseDetailResponse getCaseDetail(@PathVariable UUID caseId) {
        return fraudCaseService.getCaseDetail(caseId);
    }
}
