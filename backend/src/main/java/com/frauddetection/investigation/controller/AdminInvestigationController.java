package com.frauddetection.investigation.controller;

import com.frauddetection.investigation.dto.AddNoteRequest;
import com.frauddetection.investigation.dto.InvestigationNoteView;
import com.frauddetection.investigation.service.InvestigationNoteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/alerts")
public class AdminInvestigationController {

    private final InvestigationNoteService noteService;

    public AdminInvestigationController(InvestigationNoteService noteService) {
        this.noteService = noteService;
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
}
