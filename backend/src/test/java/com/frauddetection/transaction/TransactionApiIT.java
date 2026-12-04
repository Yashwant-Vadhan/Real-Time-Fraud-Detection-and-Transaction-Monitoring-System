package com.frauddetection.transaction;

import com.frauddetection.support.AbstractIntegrationTest;
import com.frauddetection.support.TestDataBuilders;
import org.junit.jupiter.api.Test;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 2 end-to-end transaction API integration tests (T2-012):
 * C5 (create manual), C3/C4 (customer list/detail), D4/D5 (admin search/detail),
 * covering success, validation, ownership 404, server timestamp enforcement, 401, and 403.
 */
class TransactionApiIT extends AbstractIntegrationTest {

    private final JsonParser jsonParser = JsonParserFactory.getJsonParser();

    @Test
    void manualCreateAssignsServerTimestampIgnoresSpoofedFieldsAndAppearsInCustomerAndAdminViews() throws Exception {
        UUID adminId = testData.insertUser(testData.user().admin().build());
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));

        TestDataBuilders.TestCustomer customerA = testData.insertCustomer(testData.user()
                .name("Kavya Menon")
                .email("kavya.txnapi@example.test")
                .registeredLocation("Chennai")
                .build());
        TestDataBuilders.TestCustomer customerB = testData.insertCustomer(testData.user()
                .name("Arjun Rao")
                .email("arjun.txnapi@example.test")
                .registeredLocation("Mumbai")
                .build());

        String headerA = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerA.userId()));
        String headerB = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customerB.userId()));

        // Client attempts to spoof customerId, transactionTimestamp, status, riskScore, source
        String payload = String.format("""
                {
                  "amount": 1250.50,
                  "merchantName": "Coffee Corner",
                  "transactionType": "UPI",
                  "location": "Chennai",
                  "customerId": "%s",
                  "transactionTimestamp": "2020-01-01T00:00:00Z",
                  "status": "BLOCKED",
                  "riskScore": 99,
                  "source": "FRAUD_SCENARIO"
                }
                """, customerB.customerId());

        MvcResult createResult = mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", headerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(customerA.customerId().toString()))
                .andExpect(jsonPath("$.customerName").doesNotExist())
                .andExpect(jsonPath("$.amount").value(1250.50))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.merchantName").value("Coffee Corner"))
                .andExpect(jsonPath("$.transactionType").value("UPI"))
                .andExpect(jsonPath("$.location").value("Chennai"))
                .andExpect(jsonPath("$.transactionTimestamp").value(clock.instant().toString()))
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.riskAssessment.riskScore").isNumber())
                .andReturn();

        String createdId = (String) jsonParser.parseMap(createResult.getResponse().getContentAsString()).get("id");

        // Customer A list (C3) & detail (C4)
        mockMvc.perform(get("/api/v1/customer/transactions")
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(createdId));

        mockMvc.perform(get("/api/v1/customer/transactions/{id}", createdId)
                        .header("Authorization", headerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId))
                .andExpect(jsonPath("$.riskAssessment.rawScore").doesNotExist());

        // Customer B ownership check (404)
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", createdId)
                        .header("Authorization", headerB))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // Admin search (D4) & detail (D5)
        mockMvc.perform(get("/api/v1/admin/transactions")
                        .header("Authorization", adminHeader)
                        .param("q", "kavya.txnapi@example.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(createdId))
                .andExpect(jsonPath("$.content[0].customerName").value("Kavya Menon"));

        mockMvc.perform(get("/api/v1/admin/transactions/{id}", createdId)
                        .header("Authorization", adminHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdId))
                .andExpect(jsonPath("$.customerName").value("Kavya Menon"))
                .andExpect(jsonPath("$.riskAssessment.rawScore").isNumber())
                .andExpect(jsonPath("$.riskAssessment.explanation").isNotEmpty());

        mockMvc.perform(get("/api/v1/admin/transactions/{id}", UUID.randomUUID())
                        .header("Authorization", adminHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void manualCreateRejectsValidationAndMalformedPayloadsWith400() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        String header = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));

        for (String badJson : new String[]{
                "{\"amount\":0,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Chennai\"}",
                "{\"amount\":10000000.01,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Chennai\"}",
                "{\"amount\":10.123,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Chennai\"}",
                "{\"amount\":100.00,\"merchantName\":\"   \",\"transactionType\":\"UPI\",\"location\":\"Chennai\"}",
                "{\"amount\":100.00,\"merchantName\":\"Bad\\u0007Name\",\"transactionType\":\"UPI\",\"location\":\"Chennai\"}",
                "{\"amount\":100.00,\"merchantName\":\"Shop\",\"transactionType\":\"UPI\",\"location\":\"Atlantis\"}"
        }) {
            mockMvc.perform(post("/api/v1/customer/transactions")
                            .header("Authorization", header)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(badJson))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }

        mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", header)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void enforces401And403AcrossAllTransactionEndpoints() throws Exception {
        TestDataBuilders.TestCustomer customer = testData.insertCustomer(testData.user().build());
        UUID adminId = testData.insertUser(testData.user().admin().build());

        String customerHeader = jwtHelper.bearerHeader(jwtHelper.tokenForCustomer(customer.userId()));
        String adminHeader = jwtHelper.bearerHeader(jwtHelper.tokenForAdmin(adminId));
        UUID anyId = UUID.randomUUID();
        String validBody = "{\"amount\":200.00,\"merchantName\":\"Cafe\",\"transactionType\":\"UPI\",\"location\":\"Chennai\"}";

        // Anonymous -> 401
        mockMvc.perform(post("/api/v1/customer/transactions").contentType(MediaType.APPLICATION_JSON).content(validBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customer/transactions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", anyId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/transactions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/transactions/{id}", anyId)).andExpect(status().isUnauthorized());

        // Wrong role -> 403
        mockMvc.perform(post("/api/v1/customer/transactions")
                        .header("Authorization", adminHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customer/transactions").header("Authorization", adminHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customer/transactions/{id}", anyId).header("Authorization", adminHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/transactions").header("Authorization", customerHeader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/transactions/{id}", anyId).header("Authorization", customerHeader))
                .andExpect(status().isForbidden());
    }
}
