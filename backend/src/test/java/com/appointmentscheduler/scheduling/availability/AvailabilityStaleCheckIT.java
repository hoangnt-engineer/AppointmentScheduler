package com.appointmentscheduler.scheduling.availability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.AvailabilityTestSupport;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F2-15 / S33: check true then concurrent book loses race with 409 and no partial row (T118). */
@AutoConfigureMockMvc
class AvailabilityStaleCheckIT extends AbstractIntegrationTest {

    private static final String STALE_SLOT = "2030-08-05T11:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void staleAvailabilityCheckThenBookReturnsConflictWithoutExtraRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);

        mockMvc.perform(
                        get(AvailabilityTestSupport.checkPath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_OIL.toString())
                                .param("startTime", STALE_SLOT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookable").value(true));

        String winnerBody =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE_2,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        STALE_SLOT);
        var winner =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(winnerBody))
                        .andExpect(status().isCreated())
                        .andReturn();

        UUID winnerTech =
                UUID.fromString(JsonPath.read(winner.getResponse().getContentAsString(), "$.technicianId"));
        UUID winnerBay =
                UUID.fromString(JsonPath.read(winner.getResponse().getContentAsString(), "$.serviceBayId"));

        String loserBody =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        STALE_SLOT,
                        winnerTech,
                        winnerBay);
        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loserBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before + 1);
    }
}