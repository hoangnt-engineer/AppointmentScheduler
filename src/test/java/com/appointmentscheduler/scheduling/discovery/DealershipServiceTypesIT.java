package com.appointmentscheduler.scheduling.discovery;

import static org.hamcrest.Matchers.hasItem;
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

/** F0 / FR-022: dealership service-type catalog GET. */
@AutoConfigureMockMvc
class DealershipServiceTypesIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void demoDealershipListsSeededServiceTypes() throws Exception {
        mockMvc.perform(get(DiscoveryTestSupport.serviceTypesPath(DemoIds.DEALERSHIP)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceTypes").isArray())
                .andExpect(jsonPath("$.serviceTypes.length()").value(2))
                .andExpect(jsonPath("$.serviceTypes[*].id")
                        .value(hasItem(DemoIds.SERVICE_TYPE_OIL.toString())))
                .andExpect(jsonPath("$.serviceTypes[*].id")
                        .value(hasItem(DemoIds.SERVICE_TYPE_DIESEL.toString())))
                .andExpect(jsonPath("$.serviceTypes[*].name").value(hasItem("OIL_CHANGE")))
                .andExpect(jsonPath("$.serviceTypes[*].durationMinutes").value(hasItem(60)))
                .andExpect(jsonPath("$.serviceTypes[*].durationMinutes").value(hasItem(120)));
    }

    @Test
    void unknownDealershipReturns404() throws Exception {
        UUID missing = UUID.fromString("550e8400-e29b-41d4-a716-446655449997");
        mockMvc.perform(get(DiscoveryTestSupport.serviceTypesPath(missing)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}