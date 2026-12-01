package com.appointmentscheduler.scheduling.security;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Production hardening: appointment read/mutate and list require JWT customer when enabled. */
@AutoConfigureMockMvc
@TestPropertySource(properties = "scheduling.enforce-customer-scoped-access=true")
class CustomerScopedAccessIT extends AbstractIntegrationTest {

    private static final String SLOT = "2034-02-01T09:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Test
    void anonymousListByCustomerIdReturns403() throws Exception {
        mockMvc.perform(
                        get(BookingTestSupport.bookingPath())
                                .param("customerId", DemoIds.CUSTOMER.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void anonymousCancelReturns403() throws Exception {
        UUID appointmentId = bookAnonymous();
        mockMvc.perform(post(BookingTestSupport.cancelPath(appointmentId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void ownerJwtCanCancelWhenScopedAccessEnforced() throws Exception {
        UUID appointmentId = bookAnonymous();
        mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwtTokens.validBearerWithCustomerId(DemoIds.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    private UUID bookAnonymous() throws Exception {
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE, DemoIds.SERVICE_TYPE_OIL, DemoIds.DEALERSHIP, SLOT);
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