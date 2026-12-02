package com.appointmentscheduler.scheduling.cancel;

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

/** FR-018b: optional Idempotency-Key replay and fingerprint mismatch on cancel. */
@AutoConfigureMockMvc
class CancelIdempotencyIT extends AbstractIntegrationTest {

    private static final String IDEM_KEY = "demo-cancel-it-094";
    private static final String SLOT_A = "2030-12-05T10:00:00Z";
    private static final String SLOT_B = "2030-12-05T11:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void firstCancelWithIdempotencyKeyReturns200() throws Exception {
        java.util.UUID appointmentId = bookAt(SLOT_A);
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                .header("Idempotency-Key", IDEM_KEY + "-first"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(AppointmentAssertions.appointmentCount(jdbcTemplate)).isEqualTo(before);
    }

    @Test
    void retrySameKeyReplays200WithSameBody() throws Exception {
        java.util.UUID appointmentId = bookAt(SLOT_A);
        String key = IDEM_KEY + "-retry";

        MvcResult first =
                mockMvc.perform(
                                post(BookingTestSupport.cancelPath(appointmentId))
                                        .header(
                                                "Authorization",
                                                "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                        .header("Idempotency-Key", key))
                        .andExpect(status().isOk())
                        .andReturn();
        String firstBody = first.getResponse().getContentAsString();

        String appointmentIdJson =
                JsonPath.read(firstBody, "$.id");

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                .header("Idempotency-Key", key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(appointmentIdJson))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void sameKeyDifferentAppointmentReturns400IdempotencyKeyReused() throws Exception {
        java.util.UUID appointmentA = bookAt(SLOT_A);
        java.util.UUID appointmentB = bookAt(SLOT_B);
        String key = IDEM_KEY + "-mismatch";

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentA))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                .header("Idempotency-Key", key))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentB))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                .header("Idempotency-Key", key))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    private java.util.UUID bookAt(String startTime) throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, startTime);
        MvcResult result =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isCreated())
                        .andReturn();
        return java.util.UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}