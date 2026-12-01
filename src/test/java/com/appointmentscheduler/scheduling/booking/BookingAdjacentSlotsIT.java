package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F2-14 / FR-007: adjacent `[start, end)` slots on the same technician and bay both confirm (turnover 0). */
@AutoConfigureMockMvc
class BookingAdjacentSlotsIT extends AbstractIntegrationTest {

    private static final String FIRST_START = "2030-09-10T10:00:00Z";
    private static final String SECOND_START = "2030-09-10T11:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void backToBackOnSameTechnicianAndBay_bothReturn201() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String firstBody =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        FIRST_START,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);
        String secondBody =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE_2,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SECOND_START,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(firstBody))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(secondBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value(SECOND_START));

        assertThat(AppointmentAssertions.appointmentCount(jdbcTemplate)).isEqualTo(before + 2);
    }
}