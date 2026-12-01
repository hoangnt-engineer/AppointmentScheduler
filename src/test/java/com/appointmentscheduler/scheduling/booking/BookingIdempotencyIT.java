package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** FR-010c / quickstart 7: optional Idempotency-Key replay and body-mismatch rejection. */
@AutoConfigureMockMvc
class BookingIdempotencyIT extends AbstractIntegrationTest {

    private static final String IDEM_KEY = "demo-book-it-030";
    private static final String START_T1 = "2030-08-01T10:00:00Z";
    private static final String START_T2 = "2030-08-01T11:00:00Z";
    private static final String START_MISMATCH_T1 = "2030-08-01T15:00:00Z";
    private static final String START_MISMATCH_T2 = "2030-08-01T16:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void firstPostWithIdempotencyKeyReturns201() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        START_T1);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Idempotency-Key", IDEM_KEY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty());

        assertThatExactlyOneNewRow(before);
    }

    @Test
    void retrySameKeyAndBodyReplays201WithSameAppointmentId() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        START_T1);

        MvcResult first =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body)
                                        .header("Idempotency-Key", IDEM_KEY + "-retry"))
                        .andExpect(status().isCreated())
                        .andReturn();
        String appointmentId =
                JsonPath.read(first.getResponse().getContentAsString(), "$.id");

        long afterFirst = AppointmentAssertions.appointmentCount(jdbcTemplate);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Idempotency-Key", IDEM_KEY + "-retry"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(appointmentId));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, afterFirst);
    }

    @Test
    void sameKeyDifferentBodyReturns400IdempotencyKeyReused() throws Exception {
        String bodyT1 =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        START_MISMATCH_T1);
        String bodyT2 =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        START_MISMATCH_T2);
        String key = IDEM_KEY + "-mismatch";

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(bodyT1)
                                .header("Idempotency-Key", key))
                .andExpect(status().isCreated());

        long afterFirst = AppointmentAssertions.appointmentCount(jdbcTemplate);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(bodyT2)
                                .header("Idempotency-Key", key))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, afterFirst);
    }

    private void assertThatExactlyOneNewRow(long countBefore) {
        assertThat(AppointmentAssertions.appointmentCount(jdbcTemplate)).isEqualTo(countBefore + 1);
    }
}