package com.appointmentscheduler.scheduling.availability;

import static org.hamcrest.Matchers.not;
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

/** SK-05: availability omits or rejects slots when only unqualified technicians remain free. */
@AutoConfigureMockMvc
class AvailabilitySkillGatedIT extends AbstractIntegrationTest {

    private static final String CHECK_SLOT = "2030-08-04T09:00:00Z";
    private static final String RANGE_SLOT = "2030-08-04T14:00:00Z";
    private static final String DAY_FROM = "2030-08-04T00:00:00Z";
    private static final String DAY_TO = "2030-08-04T23:59:59Z";

    @Autowired MockMvc mockMvc;

    @Test
    void dieselRangeOmitsStartWhenOnlyUnqualifiedTechIsFree() throws Exception {
        bookQualifiedDieselAtSlot(RANGE_SLOT);

        mockMvc.perform(
                        get(AvailabilityTestSupport.rangePath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_DIESEL.toString())
                                .param("from", DAY_FROM)
                                .param("to", DAY_TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[*].startTime", not(org.hamcrest.Matchers.hasItem(RANGE_SLOT))));
    }

    @Test
    void dieselCheckFalseWhenOnlyUnqualifiedTechIsFree() throws Exception {
        bookQualifiedDieselAtSlot(CHECK_SLOT);

        mockMvc.perform(
                        get(AvailabilityTestSupport.checkPath(DemoIds.DEALERSHIP))
                                .param("serviceTypeId", DemoIds.SERVICE_TYPE_DIESEL.toString())
                                .param("startTime", CHECK_SLOT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookable").value(false));
    }

    private void bookQualifiedDieselAtSlot(String startTime) throws Exception {
        String body =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_DIESEL,
                        DemoIds.DEALERSHIP,
                        startTime,
                        DemoIds.TECHNICIAN_2,
                        DemoIds.BAY_1);
        mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated());
    }
}