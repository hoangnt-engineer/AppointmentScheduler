package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FR-001c together-or-neither; SK-07 dealership / bay support (US1 #4, #9); failed validation must not
 * insert a partial appointment row (T118).
 */
@AutoConfigureMockMvc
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

    @Test
    void vehicleNotAtRequestedDealershipReturns400AndNoRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        UUID wrongDealership = UUID.fromString("550e8400-e29b-41d4-a716-446655440099");
        String body =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        wrongDealership,
                        BookingTestSupport.DEMO_START_TIME,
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

    @Test
    void bayNotSupportingServiceTypeReturns400AndNoRow() throws Exception {
        jdbcTemplate.update(
                """
                DELETE FROM bay_service_type
                WHERE service_bay_id = ? AND service_type_id = ?
                """,
                DemoIds.BAY_2,
                DemoIds.SERVICE_TYPE_DIESEL);

        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_DIESEL,
                        DemoIds.DEALERSHIP,
                        "2030-08-20T10:00:00Z",
                        DemoIds.TECHNICIAN_2,
                        DemoIds.BAY_2);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before);
    }

    @Test
    void startTimeInPastReturns400AndNoRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        "2000-01-01T10:00:00Z");

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before);
    }
}