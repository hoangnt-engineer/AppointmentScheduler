package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * SC-001 confirmed appointment includes customer, vehicle, technician, and bay; SK-04 skill-gated diesel book.
 */
@AutoConfigureMockMvc
@Disabled("T035")
class BookingHappyPathIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void skillGatedDieselAutoAssignReturns201WithFullAppointment() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_DIESEL,
                        DemoIds.DEALERSHIP,
                        BookingTestSupport.DEMO_START_TIME);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.customerId").value(DemoIds.CUSTOMER.toString()))
                .andExpect(jsonPath("$.vehicleId").value(DemoIds.VEHICLE.toString()))
                .andExpect(jsonPath("$.dealershipId").value(DemoIds.DEALERSHIP.toString()))
                .andExpect(jsonPath("$.serviceTypeId").value(DemoIds.SERVICE_TYPE_DIESEL.toString()))
                .andExpect(jsonPath("$.technicianId").value(DemoIds.TECHNICIAN_2.toString()))
                .andExpect(jsonPath("$.serviceBayId").exists())
                .andExpect(jsonPath("$.startTime").value(BookingTestSupport.DEMO_START_TIME))
                .andExpect(jsonPath("$.endTime").exists())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }
}