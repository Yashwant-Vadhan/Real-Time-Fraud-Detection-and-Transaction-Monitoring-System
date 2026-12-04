package com.frauddetection.simulation;

import com.frauddetection.auth.dto.RegisterRequest;
import com.frauddetection.auth.dto.RegisterResponse;
import com.frauddetection.auth.service.RegistrationService;
import com.frauddetection.simulation.service.AutoSimulationService;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AutoSimulationControllerIT extends AbstractIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private AutoSimulationService autoSimulationService;

    @AfterEach
    void stopAnyRuns() {
        autoSimulationService.shutdown();
    }

    @Test
    void startsQueriesStatusAndStopsAutoSimulation() throws Exception {
        RegisterResponse user = registrationService.register(
                new RegisterRequest("Auto User", "auto.sim@example.com", "Secret123", "Chennai"));
        String token = jwtHelper.tokenForCustomer(user.id());

        mockMvc.perform(get("/api/v1/customer/simulator/auto/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("IDLE"));

        mockMvc.perform(post("/api/v1/customer/simulator/auto/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":3,\"intervalSeconds\":30}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.state").value("RUNNING"))
                .andExpect(jsonPath("$.requested").value(3))
                .andExpect(jsonPath("$.intervalSeconds").value(30));

        mockMvc.perform(post("/api/v1/customer/simulator/auto/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":3,\"intervalSeconds\":30}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SIMULATION_ALREADY_RUNNING"));

        mockMvc.perform(post("/api/v1/customer/simulator/auto/stop")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("STOPPED"));
    }
}
