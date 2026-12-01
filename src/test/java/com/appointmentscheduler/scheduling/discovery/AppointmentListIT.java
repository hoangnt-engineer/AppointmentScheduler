package com.appointmentscheduler.scheduling.discovery;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

/** F3-4 / FR-023: caller-scoped appointment list GET. */
@AutoConfigureMockMvc
class AppointmentListIT extends AbstractIntegrationTest {

    private static final String SLOT = "2030-11-20T09:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void anonymousListWithoutCustomerIdReturns400() throws Exception {
        mockMvc.perform(get(BookingTestSupport.bookingPath()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void listByCustomerIdIncludesBookedAppointment() throws Exception {
        UUID appointmentId = bookOilAt(SLOT, DemoIds.VEHICLE);
        mockMvc.perform(
                        get(BookingTestSupport.bookingPath())
                                .param("customerId", DemoIds.CUSTOMER.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointments").isArray())
                .andExpect(jsonPath("$.appointments[*].id")
                        .value(hasItem(appointmentId.toString())));
    }

    @Test
    void jwtCustomerScopesListToOwner() throws Exception {
        UUID otherCustomerAppointment = bookOilAt(SLOT, DemoIds.VEHICLE_2);
        mockMvc.perform(
                        get(BookingTestSupport.bookingPath())
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER_2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointments[*].id")
                        .value(hasItem(otherCustomerAppointment.toString())));

        mockMvc.perform(
                        get(BookingTestSupport.bookingPath())
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointments[*].id")
                        .value(not(hasItem(otherCustomerAppointment.toString()))));
    }

    @Test
    void cancelledStatusFilterReturnsCancelledOnly() throws Exception {
        UUID appointmentId = bookOilAt("2030-11-21T09:00:00Z", DemoIds.VEHICLE);
        mockMvc.perform(post(BookingTestSupport.cancelPath(appointmentId))).andExpect(status().isOk());

        mockMvc.perform(
                        get(BookingTestSupport.bookingPath())
                                .param("customerId", DemoIds.CUSTOMER.toString())
                                .param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointments[*].id").value(hasItem(appointmentId.toString())))
                .andExpect(jsonPath("$.appointments[?(@.id == '%s')].status".formatted(appointmentId))
                        .value("CANCELLED"));

        mockMvc.perform(
                        get(BookingTestSupport.bookingPath())
                                .param("customerId", DemoIds.CUSTOMER.toString())
                                .param("status", "CONFIRMED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appointments[*].id")
                        .value(not(hasItem(appointmentId.toString()))));
    }

    private UUID bookOilAt(String startTime, UUID vehicleId) throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        vehicleId, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, startTime);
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