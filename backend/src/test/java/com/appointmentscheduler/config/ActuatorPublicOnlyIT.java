package com.appointmentscheduler.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * T055 — only {@code /actuator/health} (and probe sub-paths) are anonymously reachable.
 */
@AutoConfigureMockMvc
class ActuatorPublicOnlyIT extends AbstractIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void readinessProbeIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void prometheusIsNotPublic() throws Exception {
        var result = mockMvc.perform(get("/actuator/prometheus")).andReturn();
        assertThat(result.getResponse().getStatus()).isIn(403, 404);
    }

    @Test
    void infoIsNotPublic() throws Exception {
        var result = mockMvc.perform(get("/actuator/info")).andReturn();
        assertThat(result.getResponse().getStatus()).isIn(403, 404);
    }
}