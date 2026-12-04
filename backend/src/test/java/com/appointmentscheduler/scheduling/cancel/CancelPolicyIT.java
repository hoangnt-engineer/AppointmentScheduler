package com.appointmentscheduler.scheduling.cancel;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.appointmentscheduler.support.TestJwtTokens;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** US6 F4-1, F4-4: cancel policy pins (200 CANCELLED, cross-customer 403). */
@AutoConfigureMockMvc
class CancelPolicyIT extends AbstractIntegrationTest {

    private static final String SLOT_CANCEL_OK = "2030-06-26T11:00:00Z";
    private static final String SLOT_CROSS_CUSTOMER = "2030-06-26T12:00:00Z";
    private static final String SLOT_REBOOK = "2030-06-26T13:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void cancelConfirmedAppointmentReturns200WithCancelledStatus() throws Exception {
        UUID appointmentId = bookAutoAt(SLOT_CANCEL_OK);

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(appointmentId.toString()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void crossCustomerCancelReturns403() throws Exception {
        UUID appointmentId = bookAutoAt(SLOT_CROSS_CUSTOMER);

        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER_2)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void afterCancelExplicitResourcesCanBeRebooked() throws Exception {
        UUID appointmentId = bookAutoAt(SLOT_REBOOK);
        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        BookingTestSupport.autoAssignJson(
                                                DemoIds.VEHICLE_2,
                                                DemoIds.SERVICE_TYPE_OIL,
                                                DemoIds.DEALERSHIP,
                                                SLOT_REBOOK)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value(SLOT_REBOOK));
    }

    private UUID bookAutoAt(String startTime) throws Exception {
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