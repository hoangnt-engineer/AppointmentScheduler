package com.appointmentscheduler.scheduling.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Optional JWT resource server: invalid Bearer is rejected before business handlers (T021/T022). */
@AutoConfigureMockMvc
class JwtResourceServerIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void invalidBearerOnApiRouteReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/dealerships/{id}", DemoIds.DEALERSHIP)
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }
}