package com.appointmentscheduler.scheduling.availability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AvailabilityTestSupport;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** F1b, SK-06: single-slot check mirrors booking eligibility rules. */
@AutoConfigureMockMvc
class AvailabilityCheckIT extends AbstractIntegrationTest {

    private static final String DIESEL_SLOT = "2030-08-03T14:00:00Z";

    @Autowired MockMvc mockMvc;

    @Test
    void pastStartTimeReturnsNotBookable() throws Exception {
        mockMvc.perform(
                        get(AvailabilityTestSupport.checkPath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_OIL.toString())
                                .param("startTime", "2019-06-01T10:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookable").value(false));
    }

    @Test
    void oilChangeCheckReturnsBookableWhenResourcesFree() throws Exception {
        mockMvc.perform(
                        get(AvailabilityTestSupport.checkPath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_OIL.toString())
                                .param("startTime", AvailabilityTestSupport.CHECK_START_TIME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookable").value(true))
                .andExpect(jsonPath("$.technicianId").exists())
                .andExpect(jsonPath("$.serviceBayId").exists());
    }

    @Test
    void skillGatedDieselCheckFalseWhenNoQualifiedTechnicianFree() throws Exception {
        String bookBody =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_DIESEL,
                        DemoIds.DEALERSHIP,
                        DIESEL_SLOT,
                        DemoIds.TECHNICIAN_2,
                        DemoIds.BAY_1);
        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(bookBody))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        get(AvailabilityTestSupport.checkPath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_DIESEL.toString())
                                .param("startTime", DIESEL_SLOT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookable").value(false));
    }
}