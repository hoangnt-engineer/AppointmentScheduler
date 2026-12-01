package com.appointmentscheduler.scheduling.discovery;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.DemoIds;
import com.appointmentscheduler.support.DiscoveryTestSupport;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** F0 / FR-021: dealership profile GET. */
@AutoConfigureMockMvc
class DealershipGetIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void demoDealershipReturnsProfile() throws Exception {
        mockMvc.perform(get(DiscoveryTestSupport.dealershipPath(DemoIds.DEALERSHIP)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(DemoIds.DEALERSHIP.toString()))
                .andExpect(jsonPath("$.name").value("Keyloop Demo Dealership"))
                .andExpect(jsonPath("$.timeZone").value("Europe/London"));
    }

    @Test
    void unknownDealershipReturns404() throws Exception {
        UUID missing = UUID.fromString("550e8400-e29b-41d4-a716-446655449998");
        mockMvc.perform(get(DiscoveryTestSupport.dealershipPath(missing)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}