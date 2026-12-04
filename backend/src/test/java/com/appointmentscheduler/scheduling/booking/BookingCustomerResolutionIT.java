package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.appointmentscheduler.support.TestJwtTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** FR-006a: customer from vehicle owner, JWT claim, or matching optional body field (T028). */
@AutoConfigureMockMvc
class BookingCustomerResolutionIT extends AbstractIntegrationTest {

    private static final String SLOT_ANONYMOUS = "2032-03-10T10:00:00Z";
    private static final String SLOT_JWT = "2032-03-10T11:00:00Z";

    @Autowired
    MockMvc mockMvc;

    @Test
    void anonymousBookingUsesVehicleOwnerCustomer() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, SLOT_ANONYMOUS);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(DemoIds.CUSTOMER.toString()));
    }

    @Test
    void jwtWithMatchingCustomerIdBooksForTokenCustomer() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, SLOT_JWT);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Authorization", "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(DemoIds.CUSTOMER.toString()));
    }

    @Test
    void jwtCustomerIdMismatchReturns400() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, "2032-03-10T12:00:00Z");

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER_2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void malformedJwtCustomerIdClaimReturns400() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, "2032-03-10T13:00:00Z");

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithMalformedCustomerIdClaim()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void bodyCustomerIdMatchingOwnerIsAccepted() throws Exception {
        String body =
                """
                {
                  "vehicleId": "%s",
                  "serviceTypeId": "%s",
                  "dealershipId": "%s",
                  "startTime": "%s",
                  "customerId": "%s"
                }
                """
                        .formatted(
                                DemoIds.VEHICLE,
                                DemoIds.SERVICE_TYPE_OIL,
                                DemoIds.DEALERSHIP,
                                "2032-03-10T14:00:00Z",
                                DemoIds.CUSTOMER.toString());

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(DemoIds.CUSTOMER.toString()));
    }
}