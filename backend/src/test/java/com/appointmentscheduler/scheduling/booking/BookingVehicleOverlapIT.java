package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class BookingVehicleOverlapIT extends AbstractIntegrationTest {

    private static final String SLOT = "2030-09-10T09:00:00Z";

    @Autowired MockMvc mockMvc;

    @Test
    void sameVehicleCannotBookTwoOverlappingAppointments() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));
    }
}