package com.appointmentscheduler.scheduling.reschedule;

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

/**
 * US7 cancelled-state reschedule rules. {@link RescheduleConflictIT} covers 409 for the owner;
 * this class covers ownership denial on a cancelled row.
 */
@AutoConfigureMockMvc
class RescheduleCancelledIT extends AbstractIntegrationTest {

    private static final String T1 = "2030-12-02T09:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void rescheduleCancelledWithWrongCustomerReturns403() throws Exception {
        UUID appointmentId =
                bookExplicit(T1, DemoIds.TECHNICIAN_2, DemoIds.BAY_2, DemoIds.VEHICLE);
        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post(BookingTestSupport.reschedulePath(appointmentId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BookingTestSupport.rescheduleJson("2030-12-02T14:00:00Z"))
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER_2)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    private UUID bookExplicit(
            String startTime, UUID technicianId, UUID serviceBayId, UUID vehicleId) throws Exception {
        String body =
                BookingTestSupport.explicitPairJson(
                        vehicleId,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        startTime,
                        technicianId,
                        serviceBayId);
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