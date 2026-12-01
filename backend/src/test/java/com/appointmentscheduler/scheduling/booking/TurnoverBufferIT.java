package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Quickstart scenario 11 — FR-025: turnover blocks the slot immediately after a job ends. */
@AutoConfigureMockMvc
@TestPropertySource(properties = "scheduling.turnover-minutes=15")
class TurnoverBufferIT extends AbstractIntegrationTest {

    private static final String FIRST_START = "2030-01-07T08:00:00Z";
    private static final String SECOND_START = "2030-01-07T09:00:00Z";

    @Autowired MockMvc mockMvc;

    @Test
    void backToBackOnSameResources_withTurnover_secondBookReturns409() throws Exception {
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
                .andExpect(status().isConflict());
    }
}