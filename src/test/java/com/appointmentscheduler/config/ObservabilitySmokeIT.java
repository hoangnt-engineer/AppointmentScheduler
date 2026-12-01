package com.appointmentscheduler.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** T081 — health probes and booking.conflicts metric (NFR-002). */
@AutoConfigureMockMvc
class ObservabilitySmokeIT extends AbstractIntegrationTest {

    private static final String SLOT = "2030-12-01T10:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired MeterRegistry meterRegistry;

    @Test
    void healthEndpointsRespond() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void bookingConflictIncrementsCounter() throws Exception {
        double before = meterRegistry.get("booking.conflicts").counter().count();
        String body =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);
        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isConflict());
        double after = meterRegistry.get("booking.conflicts").counter().count();
        org.assertj.core.api.Assertions.assertThat(after).isGreaterThan(before);
    }
}