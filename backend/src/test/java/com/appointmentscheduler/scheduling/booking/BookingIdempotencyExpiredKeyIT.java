package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyRepository;
import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Idempotency row past TTL must not block key reuse or lose replay state. */
@AutoConfigureMockMvc
class BookingIdempotencyExpiredKeyIT extends AbstractIntegrationTest {

    private static final String KEY = "expired-key-reuse-integration";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired BookingIdempotencyRepository bookingIdempotencyRepository;

    @Test
    void sameKeyAfterExpiryCreatesNewBookingAndReplaysSecondResult() throws Exception {
        String slotA = "2033-04-10T10:00:00Z";
        String slotB = "2033-04-10T11:00:00Z";
        String bodyA =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, slotA);
        String bodyB =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE_2, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, slotB);

        MvcResult first =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(bodyA)
                                        .header("Idempotency-Key", KEY))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID firstId = appointmentIdFrom(first);

        jdbcTemplate.update(
                "UPDATE booking_idempotency SET expires_at = ? WHERE idempotency_key = ?",
                Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)),
                KEY);
        assertThat(bookingIdempotencyRepository.findByIdempotencyKey(KEY)).isPresent();

        MvcResult second =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(bodyB)
                                        .header("Idempotency-Key", KEY))
                        .andExpect(status().isCreated())
                        .andReturn();
        UUID secondId = appointmentIdFrom(second);
        assertThat(secondId).isNotEqualTo(firstId);
        assertThat(bookingIdempotencyRepository.findByIdempotencyKey(KEY)).isPresent();

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(bodyB)
                                .header("Idempotency-Key", KEY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(secondId.toString()));
    }

    private UUID appointmentIdFrom(MvcResult result) throws Exception {
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}