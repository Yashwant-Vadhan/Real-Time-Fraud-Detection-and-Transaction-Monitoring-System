package com.frauddetection.investigation.controller;

import com.frauddetection.alert.domain.InvestigationStatus;
import com.frauddetection.common.dto.PageResponse;
import com.frauddetection.investigation.dto.AddNoteRequest;
import com.frauddetection.investigation.dto.AdminAlertDetailResponse;
import com.frauddetection.investigation.dto.AdminAlertListItem;
import com.frauddetection.investigation.dto.ChangeAlertStatusRequest;
import com.frauddetection.investigation.dto.InvestigationNoteView;
import com.frauddetection.investigation.service.AdminAlertQueryService;
import com.frauddetection.investigation.service.InvestigationNoteService;
import com.frauddetection.investigation.service.InvestigationService;
import com.frauddetection.risk.domain.RiskClassification;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/alerts")
public class AdminInvestigationController {

    private final InvestigationNoteService noteService;
    private final InvestigationService investigationService;
    private final AdminAlertQueryService adminAlertQueryService;

    public AdminInvestigationController(
            InvestigationNoteService noteService,
            InvestigationService investigationService,
            AdminAlertQueryService adminAlertQueryService) {
        this.noteService = noteService;
        this.investigationService = investigationService;
        this.adminAlertQueryService = adminAlertQueryService;
    }

    @GetMapping
    public PageResponse<AdminAlertListItem> listAlerts(
            @RequestParam(required = false) InvestigationStatus investigationStatus,
            @RequestParam(required = false) RiskClassification riskClassification,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return adminAlertQueryService.listAlerts(
                investigationStatus, riskClassification, customerId, from, to, page, size, sort);
    }

    @GetMapping("/{alertId}")
    public AdminAlertDetailResponse getAlertDetail(@PathVariable UUID alertId) {
        return investigationService.getAlertDetail(alertId);
    }

    @PostMapping("/{alertId}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public InvestigationNoteView addNote(
            @PathVariable UUID alertId,
            @Valid @RequestBody AddNoteRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        UUID adminId = UUID.fromString(jwt.getSubject());
        return noteService.addNote(alertId, adminId, request.note());
    }

    @PostMapping("/{alertId}/status")
    public AdminAlertDetailResponse changeStatus(
            @PathVariable UUID alertId,
            @Valid @RequestBody ChangeAlertStatusRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        UUID adminId = UUID.fromString(jwt.getSubject());
        return investigationService.changeStatus(
                alertId, adminId, request.status(), request.findings(), request.reason());
    }
}
