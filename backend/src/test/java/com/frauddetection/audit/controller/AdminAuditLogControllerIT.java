package com.frauddetection.audit.controller;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.domain.AuditLog;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminAuditLogControllerIT extends AbstractIntegrationTest {

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void anonymousGets401AndCustomerGets403() throws Exception {
        var customerId = testData.insertUser(
                testData.user().email("cust@example.com").role("CUSTOMER").build());

        mockMvc.perform(get("/api/v1/admin/audit-logs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header("Authorization", "Bearer " + token(customerId, "CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void filtersAloneAndCombinedOrdersNewestFirstAndCapsPageSizeAt100() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin@fraud.local").role("ADMIN").build());
        var aliceId = testData.insertUser(
                testData.user().email("alice.kumar@example.com").role("CUSTOMER").build());

        Instant t1 = Instant.parse("2026-12-04T08:00:00Z");
        Instant t2 = t1.plus(1, ChronoUnit.HOURS);
        Instant t3 = t1.plus(2, ChronoUnit.HOURS);

        auditLogRepository.save(new AuditLog(
                aliceId,
                "alice.kumar@example.com",
                "CUSTOMER",
                AuditAction.USER_REGISTERED,
                "USER",
                aliceId.toString(),
                Map.of("email", "alice.kumar@example.com"),
                t1));

        auditLogRepository.save(new AuditLog(
                adminId,
                "admin@fraud.local",
                "ADMIN",
                AuditAction.RULE_CONFIG_UPDATED,
                "RULE",
                "HIGH_VALUE",
                Map.of("weight", 25),
                t2));

        auditLogRepository.save(new AuditLog(
                adminId,
                "admin@fraud.local",
                "ADMIN",
                AuditAction.ALERT_NOTE_ADDED,
                "ALERT",
                "alert-1",
                Map.of("noteId", "n-1"),
                t3));

        String adminToken = token(adminId, "ADMIN");

        // Default query: newest-first ordering and page size capped at 100
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("size", "500")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[0].action").value("ALERT_NOTE_ADDED"))
                .andExpect(jsonPath("$.content[1].action").value("RULE_CONFIG_UPDATED"))
                .andExpect(jsonPath("$.content[2].action").value("USER_REGISTERED"));

        // Filter: actor email contains (case-insensitive)
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("actor", "KUMAR")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].actorEmail").value("alice.kumar@example.com"));

        // Filter: action
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("action", "RULE_CONFIG_UPDATED")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].entityId").value("HIGH_VALUE"));

        // Filter: entityType (case-insensitive)
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("entityType", "alert")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].action").value("ALERT_NOTE_ADDED"));

        // Filter: inclusive date range
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("from", t2.toString())
                        .param("to", t2.toString())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].action").value("RULE_CONFIG_UPDATED"));

        // Combined filters + pagination
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("actor", "admin@fraud")
                        .param("action", "ALERT_NOTE_ADDED")
                        .param("entityType", "ALERT")
                        .param("from", t2.toString())
                        .param("to", t3.toString())
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].entityId").value("alert-1"));
    }

    @Test
    void noMutatingEndpointExistsForAuditLogs() throws Exception {
        var adminId = testData.insertUser(
                testData.user().email("admin2@fraud.local").role("ADMIN").build());
        String adminToken = token(adminId, "ADMIN");

        var postResult = mockMvc.perform(post("/api/v1/admin/audit-logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("Authorization", "Bearer " + adminToken))
                .andReturn();
        assertThat(postResult.getResponse().getStatus()).isGreaterThanOrEqualTo(400);

        var putResult = mockMvc.perform(put("/api/v1/admin/audit-logs/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("Authorization", "Bearer " + adminToken))
                .andReturn();
        assertThat(putResult.getResponse().getStatus()).isGreaterThanOrEqualTo(400);

        var deleteResult = mockMvc.perform(delete("/api/v1/admin/audit-logs/1")
                        .header("Authorization", "Bearer " + adminToken))
                .andReturn();
        assertThat(deleteResult.getResponse().getStatus()).isGreaterThanOrEqualTo(400);
    }

    private String token(java.util.UUID userId, String role) {
        Instant now = Instant.now();
        return jwtHelper.token(userId, role, now.minusSeconds(60), now.plusSeconds(3600));
    }
}
