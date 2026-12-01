package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Quickstart scenario 11 — FR-024: booking outside Mon–Fri 08:00–17:00 local is rejected. */
@AutoConfigureMockMvc
@TestPropertySource(properties = "scheduling.enforce-opening-hours=true")
class OpeningHoursIT extends AbstractIntegrationTest {

    private static final String MONDAY_BEFORE_OPEN = "2030-01-07T07:30:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void bookBeforeLocalOpeningHours_returns400AndNoRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        MONDAY_BEFORE_OPEN,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before);
    }
}