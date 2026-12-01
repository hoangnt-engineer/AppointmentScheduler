package com.appointmentscheduler.scheduling.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.DemoIds;
import com.appointmentscheduler.support.TestJwtTokens;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** US5 F8-1/F8-3 (T096): manager admin stub happy path and cross-dealership deny. */
@AutoConfigureMockMvc
class AdminResourceIT extends AbstractIntegrationTest {

    private static final UUID OTHER_DEALERSHIP = UUID.fromString("550e8400-e29b-41d4-a716-446655449901");

    @Autowired MockMvc mockMvc;

    @Test
    void anonymousAdminCallReturns401() throws Exception {
        mockMvc.perform(
                        post("/api/v1/admin/dealerships/{dealershipId}/service-bays", DemoIds.DEALERSHIP)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\":\"BAY-STUB-ANON\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void managerCreatesServiceBayForOwnDealership() throws Exception {
        mockMvc.perform(
                        post("/api/v1/admin/dealerships/{dealershipId}/service-bays", DemoIds.DEALERSHIP)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\":\"BAY-STUB-1\"}")
                                .header("Authorization", "Bearer " + TestJwtTokens.validManagerBearer(DemoIds.DEALERSHIP)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dealershipId").value(DemoIds.DEALERSHIP.toString()))
                .andExpect(jsonPath("$.code").value("BAY-STUB-1"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void managerCannotModifyAnotherDealership() throws Exception {
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/dealerships/{dealershipId}/technicians/{technicianId}",
                                        OTHER_DEALERSHIP,
                                        DemoIds.TECHNICIAN_1)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"active\":false}")
                                .header("Authorization", "Bearer " + TestJwtTokens.validManagerBearer(DemoIds.DEALERSHIP)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}