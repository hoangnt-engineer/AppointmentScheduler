package com.appointmentscheduler.scheduling.cancel;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AvailabilityTestSupport;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** US6 SC-007: book → GET → cancel releases the slot for availability/booking. */
@AutoConfigureMockMvc
class CancelAppointmentIT extends AbstractIntegrationTest {

    private static final String SLOT = "2030-09-10T10:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void bookGetCancelReleasesSlot() throws Exception {
        String bookBody =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, SLOT);
        MvcResult booked =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(bookBody))
                        .andExpect(status().isCreated())
                        .andReturn();

        String appointmentId = objectMapper.readTree(booked.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(
                        get(BookingTestSupport.appointmentPath(java.util.UUID.fromString(appointmentId)))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(java.util.UUID.fromString(appointmentId)))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(
                        get(AvailabilityTestSupport.checkPath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_OIL.toString())
                                .param("startTime", SLOT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookable").value(true));
    }
}