package com.frauddetection.risk;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies role-specific {@code RiskAssessmentView} serialization on C5, C4, and D5 (T3-013, DESIGN §4.4, §10.2).
 */
class RiskAssessmentViewsIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void customerEndpointsOmitAdminOnlyFieldsWhileAdminEndpointIncludesThem() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user()
                .name("Meera Nair")
                .email("meera.views@example.test")
                .registeredLocation("Chennai")
                .build());
        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        // Triggers HIGH_VALUE (30) + UNUSUAL_SPENDING fallback (20) + UNUSUAL_LOCATION (15) = 65 (HIGH_RISK / BLOCKED)
        String createBody = """
                {
                  "amount": 75000.00,
                  "merchantName": "Jewel Palace",
                  "transactionType": "CARD",
                  "location": "Mumbai"
                }
                """;

        // C5: POST /api/v1/customer/transactions
        MvcResult createResult = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", customerHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();

        String createJson = createResult.getResponse().getContentAsString();
        JsonNode createNode = OBJECT_MAPPER.readTree(createJson);
        assertCustomerAssessmentContract(createNode, createJson);

        String txId = createNode.get("id").asText();

        // C4: GET /api/v1/customer/transactions/{transactionId}
        MvcResult customerDetailResult = mockMvc.perform(get("/api/v1/customer/transactions/{id}", txId)
                        .header("Authorization", customerHeader))
                .andExpect(status().isOk())
                .andReturn();

        String customerDetailJson = customerDetailResult.getResponse().getContentAsString();
        assertCustomerAssessmentContract(OBJECT_MAPPER.readTree(customerDetailJson), customerDetailJson);

        // D5: GET /api/v1/admin/transactions/{transactionId}
        MvcResult adminDetailResult = mockMvc.perform(get("/api/v1/admin/transactions/{id}", txId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode adminNode = OBJECT_MAPPER.readTree(adminDetailResult.getResponse().getContentAsString());
        assertThat(adminNode.get("customerName").asText()).isEqualTo("Meera Nair");
        assertThat(adminNode.get("status").asText()).isEqualTo("BLOCKED");
        assertThat(adminNode.get("riskScore").asInt()).isEqualTo(65);
        assertThat(adminNode.get("riskClassification").asText()).isEqualTo("HIGH_RISK");

        JsonNode adminAssessment = adminNode.get("riskAssessment");
        assertThat(adminAssessment.get("riskScore").asInt()).isEqualTo(65);
        assertThat(adminAssessment.get("rawScore").asInt()).isEqualTo(65);
        assertThat(adminAssessment.get("classification").asText()).isEqualTo("HIGH_RISK");
        assertThat(adminAssessment.get("explanation").asText())
                .contains("Risk score 65/100 (HIGH_RISK); status BLOCKED.")
                .contains("rule-based indicator, not a probability of fraud");
        assertThat(adminAssessment.get("assessedAt").asText()).isNotBlank();

        JsonNode snapshot = adminAssessment.get("configSnapshot");
        assertThat(snapshot.get("thresholds").get("suspiciousMin").asInt()).isEqualTo(30);
        assertThat(snapshot.get("thresholds").get("highRiskMin").asInt()).isEqualTo(60);
        assertThat(snapshot.get("rules").get("HIGH_VALUE").get("weight").asInt()).isEqualTo(30);
        assertThat(snapshot.get("rules").get("UNUSUAL_SPENDING").get("weight").asInt()).isEqualTo(20);
        assertThat(snapshot.get("rules").get("UNUSUAL_LOCATION").get("weight").asInt()).isEqualTo(15);

        JsonNode rules = adminAssessment.get("triggeredRules");
        assertThat(rules).hasSize(3);
        for (JsonNode rule : rules) {
            assertThat(rule.get("ruleCode").asText()).isNotBlank();
            assertThat(rule.get("ruleName").asText()).isNotBlank();
            assertThat(rule.get("weight").asInt()).isPositive();
            assertThat(rule.get("contribution").asInt()).isPositive();
            assertThat(rule.get("reason").asText()).isNotBlank();
            assertThat(rule.get("customerSummary").asText()).isNotBlank();
            assertThat(rule.get("evidence").isObject()).isTrue();
        }
    }

    private static void assertCustomerAssessmentContract(JsonNode root, String rawJson) {
        assertThat(root.has("customerName")).isFalse();
        assertThat(root.get("status").asText()).isEqualTo("BLOCKED");
        assertThat(root.get("riskScore").asInt()).isEqualTo(65);
        assertThat(root.get("riskClassification").asText()).isEqualTo("HIGH_RISK");

        JsonNode assessment = root.get("riskAssessment");
        assertThat(assessment.get("riskScore").asInt()).isEqualTo(65);
        assertThat(assessment.get("classification").asText()).isEqualTo("HIGH_RISK");
        assertThat(assessment.get("assessedAt").asText()).isNotBlank();

        assertThat(assessment.has("rawScore")).isFalse();
        assertThat(assessment.has("explanation")).isFalse();
        assertThat(assessment.has("configSnapshot")).isFalse();

        JsonNode rules = assessment.get("triggeredRules");
        assertThat(rules).hasSize(3);
        for (JsonNode rule : rules) {
            assertThat(rule.get("ruleCode").asText()).isNotBlank();
            assertThat(rule.get("ruleName").asText()).isNotBlank();
            assertThat(rule.get("customerSummary").asText()).isNotBlank();
            assertThat(rule.has("weight")).isFalse();
            assertThat(rule.has("contribution")).isFalse();
            assertThat(rule.has("reason")).isFalse();
            assertThat(rule.has("evidence")).isFalse();
        }

        assertThat(rawJson).doesNotContain("\"rawScore\"");
        assertThat(rawJson).doesNotContain("\"explanation\"");
        assertThat(rawJson).doesNotContain("\"configSnapshot\"");
        assertThat(rawJson).doesNotContain("\"evidence\"");
        assertThat(rawJson).doesNotContain("\"reason\"");
        assertThat(rawJson).doesNotContain("\"weight\"");
        assertThat(rawJson).doesNotContain("\"contribution\"");
    }
}
