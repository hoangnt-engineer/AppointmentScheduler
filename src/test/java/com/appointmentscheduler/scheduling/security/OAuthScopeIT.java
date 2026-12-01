package com.appointmentscheduler.scheduling.security;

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

/** US4 F7-1/F7-2 (T095): scope and audience when Bearer JWT is used on booking POST. */
@AutoConfigureMockMvc
class OAuthScopeIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void bookingWithValidJwtMissingBookingScopeReturns403() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        "2033-01-15T10:00:00Z");

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header(
                                        "Authorization",
                                        "Bearer "
                                                + TestJwtTokens.validBearerWithCustomerIdMissingBookingScope(
                                                        DemoIds.CUSTOMER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void bookingWithWrongAudienceReturns401() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        "2033-01-15T11:00:00Z");

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header(
                                        "Authorization",
                                        "Bearer "
                                                + TestJwtTokens.validBearerWithCustomerIdWrongAudience(DemoIds.CUSTOMER)))
                .andExpect(status().isUnauthorized());
    }
}