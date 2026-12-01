package com.appointmentscheduler.scheduling.availability;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AvailabilityTestSupport;
import com.appointmentscheduler.support.DemoIds;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** F1-5: range span greater than 31 days is rejected with stable code. */
@AutoConfigureMockMvc
class AvailabilityRangeLimitIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void rangeSpanBeyond31DaysReturnsRangeTooWide() throws Exception {
        mockMvc.perform(
                        get(AvailabilityTestSupport.rangePath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_OIL.toString())
                                .param("from", AvailabilityTestSupport.WIDE_RANGE_FROM)
                                .param("to", AvailabilityTestSupport.WIDE_RANGE_TO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RANGE_TOO_WIDE"));
    }
}