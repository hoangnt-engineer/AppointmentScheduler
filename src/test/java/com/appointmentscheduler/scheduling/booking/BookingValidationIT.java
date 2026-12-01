package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** FR-001c together-or-neither; failed validation must not insert a partial appointment row (T118). */
@AutoConfigureMockMvc
@Disabled("T035")
class BookingValidationIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void technicianIdWithoutServiceBayIdReturns400AndNoRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.partialTechnicianOnlyJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        BookingTestSupport.DEMO_START_TIME,
                        DemoIds.TECHNICIAN_1);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before);
    }

    @Test
    void serviceBayIdWithoutTechnicianIdReturns400AndNoRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.partialBayOnlyJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        BookingTestSupport.DEMO_START_TIME,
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