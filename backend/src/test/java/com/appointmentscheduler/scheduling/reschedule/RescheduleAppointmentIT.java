package com.appointmentscheduler.scheduling.reschedule;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** US7 F5-1: reschedule updates interval and frees the former slot. */
@AutoConfigureMockMvc
class RescheduleAppointmentIT extends AbstractIntegrationTest {

    private static final String T1 = "2030-10-01T09:00:00Z";
    private static final String T2 = "2030-10-01T14:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void rescheduleUpdatesIntervalAndReleasesOriginalSlot() throws Exception {
        UUID appointmentId = bookOilAt(T1);

        mockMvc.perform(
                        post(BookingTestSupport.reschedulePath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BookingTestSupport.rescheduleJson(T2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value(T2))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(
                        get(BookingTestSupport.appointmentPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value(T2));

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        BookingTestSupport.autoAssignJson(
                                                DemoIds.VEHICLE,
                                                DemoIds.SERVICE_TYPE_OIL,
                                                DemoIds.DEALERSHIP,
                                                T1)))
                .andExpect(status().isCreated());
    }

    private UUID bookOilAt(String startTime) throws Exception {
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
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}