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

/** US7 SC-008: conflict on reschedule leaves row unchanged; cancelled → 409. */
@AutoConfigureMockMvc
class RescheduleConflictIT extends AbstractIntegrationTest {

    private static final String T1 = "2030-11-15T09:00:00Z";
    private static final String T2 = "2030-11-15T14:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void rescheduleConflictReturns409AndKeepsCurrentInterval() throws Exception {
        bookExplicit(T1, DemoIds.TECHNICIAN_1, DemoIds.BAY_1, DemoIds.VEHICLE);
        UUID movableId = bookExplicit(T2, DemoIds.TECHNICIAN_1, DemoIds.BAY_1, DemoIds.VEHICLE_2);

        mockMvc.perform(
                        post(BookingTestSupport.reschedulePath(movableId))
                                .header(
                                        "Authorization",
                                        "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER_2))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        BookingTestSupport.rescheduleExplicitPairJson(
                                                T1, DemoIds.TECHNICIAN_1, DemoIds.BAY_1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_CONFLICT"));

        mockMvc.perform(
                        get(BookingTestSupport.appointmentPath(movableId))
                                .header(
                                        "Authorization",
                                        "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER_2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value(T2));
    }

    @Test
    void rescheduleCancelledAppointmentReturns409() throws Exception {
        UUID appointmentId =
                bookExplicit("2030-11-16T09:00:00Z", DemoIds.TECHNICIAN_2, DemoIds.BAY_2, DemoIds.VEHICLE);
        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post(BookingTestSupport.reschedulePath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BookingTestSupport.rescheduleJson("2030-11-16T14:00:00Z")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPOINTMENT_NOT_CONFIRMABLE"));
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