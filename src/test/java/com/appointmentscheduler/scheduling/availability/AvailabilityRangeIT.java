package com.appointmentscheduler.scheduling.availability;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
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

/** F1-1, SK-06: range list returns full-duration slots; includes skill-gated service type case. */
@AutoConfigureMockMvc
class AvailabilityRangeIT extends AbstractIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void oilChangeRangeReturnsBookableSlotsWithPairIds() throws Exception {
        mockMvc.perform(
                        get(AvailabilityTestSupport.rangePath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_OIL.toString())
                                .param("from", AvailabilityTestSupport.RANGE_FROM)
                                .param("to", AvailabilityTestSupport.RANGE_TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots").isArray())
                .andExpect(jsonPath("$.slots[0].startTime").exists())
                .andExpect(jsonPath("$.slots[0].endTime").exists())
                .andExpect(jsonPath("$.slots[0].technicianId").exists())
                .andExpect(jsonPath("$.slots[0].serviceBayId").exists());
    }

    @Test
    void skillGatedDieselRangeOnlySurfacesQualifiedTechnicianPairs() throws Exception {
        mockMvc.perform(
                        get(AvailabilityTestSupport.rangePath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_DIESEL.toString())
                                .param("from", AvailabilityTestSupport.RANGE_FROM)
                                .param("to", AvailabilityTestSupport.RANGE_TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots").isArray())
                .andExpect(jsonPath("$.slots").isNotEmpty())
                .andExpect(jsonPath("$.slots[*].technicianId")
                        .value(everyItem(is(DemoIds.TECHNICIAN_2.toString()))));
    }
}