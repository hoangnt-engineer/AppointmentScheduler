package com.appointmentscheduler.scheduling.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/**
 * US1 #13, FR-011a: invalid or expired Bearer on POST /appointments yields 401 (mockJwt in CI).
 */
@AutoConfigureMockMvc
class AuthJwtIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void invalidBearerOnBookReturns401() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        BookingTestSupport.DEMO_START_TIME);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredBearerOnBookReturns401() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        BookingTestSupport.DEMO_START_TIME);

        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Authorization", "Bearer " + TestJwtTokens.expiredBearerToken()))
                .andExpect(status().isUnauthorized());
    }
}