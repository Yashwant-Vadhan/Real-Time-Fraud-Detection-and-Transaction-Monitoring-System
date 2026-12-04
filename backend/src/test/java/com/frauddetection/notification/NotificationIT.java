package com.frauddetection.notification;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests for notification creation via pipeline, DESIGN §8.4 templates,
 * unread filtering, read-state transitions, and customer isolation (T4-016).
 */
class NotificationIT extends AbstractIntegrationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void pipelineNotificationsMatchDesign84TemplatesAndRespectReadStateAndIsolation() throws Exception {
        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .email("a.notifit@example.test")
                .registeredLocation("Chennai")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .email("b.notifit@example.test")
                .registeredLocation("Mumbai")
                .build());
        String headerA = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));
        String headerB = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerB.userId()));

        // SUSPICIOUS + HIGH_RISK for A
        mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 30000.00,
                                  "merchantName": "Metro Mart",
                                  "transactionType": "CARD",
                                  "location": "Mumbai"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 60000.00,
                                  "merchantName": "Jewel Palace",
                                  "transactionType": "CARD",
                                  "location": "Delhi"
                                }
                                """))
                .andExpect(status().isCreated());

        // List all notifications for A
        MvcResult listRes = mockMvc.perform(get("/api/v1/customer/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andReturn();

        JsonNode items = OBJECT_MAPPER.readTree(listRes.getResponse().getContentAsString()).get("content");
        String body = listRes.getResponse().getContentAsString();
        assertThat(body)
                .contains("Transaction blocked")
                .contains("Your payment of ₹60000.00 to Jewel Palace was blocked as high risk.")
                .contains("Transaction flagged for review")
                .contains("Your payment of ₹30000.00 to Metro Mart was flagged for review.")
                .doesNotContain("threshold", "weight", "HIGH_VALUE", "UNUSUAL_");

        String firstNotifId = items.get(0).get("id").asString();

        // Customer B gets 404 when attempting to mark A's notification read
        mockMvc.perform(post("/api/v1/customer/notifications/{id}/read", firstNotifId)
                        .header("Authorization", headerB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // Customer A marks first notification read (204 No Content)
        mockMvc.perform(post("/api/v1/customer/notifications/{id}/read", firstNotifId)
                        .header("Authorization", headerA))
                .andExpect(status().isNoContent());

        // Only 1 unread remains
        mockMvc.perform(get("/api/v1/customer/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));

        // Mark all read (204 No Content)
        mockMvc.perform(post("/api/v1/customer/notifications/read-all")
                        .header("Authorization", headerA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/customer/notifications")
                        .param("unreadOnly", "true")
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));
    }
}
