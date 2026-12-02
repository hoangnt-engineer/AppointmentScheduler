package com.appointmentscheduler.scheduling.reschedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** SC-008 F5-6: parallel reschedules into one occupied slot yield one success and one conflict. */
@AutoConfigureMockMvc
class ConcurrentRescheduleIT extends AbstractIntegrationTest {

    private static final String TARGET = "2030-12-06T11:00:00Z";
    private static final String A_AT = "2030-12-06T14:00:00Z";
    private static final String B_AT = "2030-12-06T15:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void parallelReschedulesIntoSameOccupiedSlotOneOkOneConflict() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        UUID movableA = bookExplicit(A_AT, DemoIds.TECHNICIAN_2, DemoIds.BAY_2, DemoIds.VEHICLE);
        UUID movableB = bookExplicit(B_AT, DemoIds.TECHNICIAN_2, DemoIds.BAY_2, DemoIds.VEHICLE_2);

        String targetBody =
                BookingTestSupport.rescheduleExplicitPairJson(
                        TARGET, DemoIds.TECHNICIAN_1, DemoIds.BAY_1);

        List<MvcResult> results = parallelReschedule(movableA, movableB, targetBody);
        List<Integer> statuses = results.stream().map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);

        MvcResult loser =
                results.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        String conflictCode =
                JsonPath.read(loser.getResponse().getContentAsString(), "$.code");
        assertThat(conflictCode).isEqualTo("BOOKING_CONFLICT");

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before + 2);
    }

    private List<MvcResult> parallelReschedule(UUID idA, UUID idB, String body) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first =
                    pool.submit(
                            () ->
                                    runParallelReschedule(
                                            mockMvc,
                                            idA,
                                            body,
                                            BookingTestSupport.customerIdForVehicle(DemoIds.VEHICLE),
                                            ready,
                                            start));
            Future<MvcResult> second =
                    pool.submit(
                            () ->
                                    runParallelReschedule(
                                            mockMvc,
                                            idB,
                                            body,
                                            BookingTestSupport.customerIdForVehicle(DemoIds.VEHICLE_2),
                                            ready,
                                            start));
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            results.add(first.get(60, TimeUnit.SECONDS));
            results.add(second.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static MvcResult runParallelReschedule(
            MockMvc mockMvc,
            UUID appointmentId,
            String body,
            UUID ownerCustomerId,
            CountDownLatch ready,
            CountDownLatch start)
            throws Exception {
        ready.countDown();
        start.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(
                        post(BookingTestSupport.reschedulePath(appointmentId))
                                .header(
                                        "Authorization",
                                        "Bearer " + BookingTestSupport.bearerForCustomer(ownerCustomerId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andReturn();
    }

    private UUID bookExplicit(
            String startTime, UUID technicianId, UUID serviceBayId, UUID vehicleId) throws Exception {
        String bookingBody =
                BookingTestSupport.explicitPairJson(
                        vehicleId,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        startTime,
                        technicianId,
                        serviceBayId);
        MvcResult result =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(bookingBody))
                        .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}