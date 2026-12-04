package com.frauddetection.fraud.controller;

import com.frauddetection.audit.domain.AuditAction;
import com.frauddetection.audit.repository.AuditLogRepository;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminRuleControllerIT extends AbstractIntegrationTest {

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void customerTokenIsRejectedWith403() throws Exception {
        var customer = testData.insertCustomer(testData.user().build());
        String token = jwtHelper.tokenForCustomer(customer.userId());

        mockMvc.perform(get("/api/v1/admin/rules")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void returnsRulesUpdatesWithOptimisticLockingWarningsAndAudits() throws Exception {
        var adminId = testData.insertUser(testData.user().admin().build());
        String adminToken = jwtHelper.tokenForAdmin(adminId);

        mockMvc.perform(get("/api/v1/admin/rules")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rules", hasSize(5)))
                .andExpect(jsonPath("$.weightSum").value(100))
                .andExpect(jsonPath("$.warnings", hasSize(0)))
                .andExpect(jsonPath("$.classificationThresholds.suspiciousMin").value(30))
                .andExpect(jsonPath("$.classificationThresholds.highRiskMin").value(60));

        String invalidPayload = """
                {
                  "enabled": true,
                  "weight": 45,
                  "params": { "lookbackDays": 999, "unknownKey": 1 },
                  "version": 0
                }
                """;
        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isArray());

        String validUpdate = """
                {
                  "enabled": true,
                  "weight": 25,
                  "params": { "lookbackDays": 90 },
                  "version": 0
                }
                """;
        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validUpdate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rule.weight").value(25))
                .andExpect(jsonPath("$.rule.version").value(1))
                .andExpect(jsonPath("$.warnings", hasSize(1)));

        mockMvc.perform(put("/api/v1/admin/rules/UNUSUAL_LOCATION")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validUpdate))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFIG_VERSION_CONFLICT"));

        String thresholdsUpdate = """
                {
                  "suspiciousMin": 25,
                  "highRiskMin": 55,
                  "version": 0
                }
                """;
        mockMvc.perform(put("/api/v1/admin/classification-thresholds")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(thresholdsUpdate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suspiciousMin").value(25))
                .andExpect(jsonPath("$.highRiskMin").value(55))
                .andExpect(jsonPath("$.version").value(1));

        assertThat(auditLogRepository.findAll())
                .anyMatch(a -> a.getAction() == AuditAction.RULE_CONFIG_UPDATED
                        && a.getDetails().containsKey("before")
                        && a.getDetails().containsKey("after"))
                .anyMatch(a -> a.getAction() == AuditAction.CLASSIFICATION_THRESHOLDS_UPDATED
                        && a.getDetails().containsKey("before")
                        && a.getDetails().containsKey("after"));
    }
}
