package com.appointmentscheduler.scheduling.cancel;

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

/** US6 F4-7: concurrent cancel and book for the same slot leave at most one confirmed winner. */
@AutoConfigureMockMvc
class ConcurrentCancelBookIT extends AbstractIntegrationTest {

    private static final String SLOT = "2030-12-04T10:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void parallelCancelAndBookSameSlotAtMostOneConfirmedOccupant() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        UUID appointmentId = bookExplicitAt(SLOT);
        String bookBody =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE_2,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);

        List<MvcResult> results = parallelCancelAndBook(appointmentId, bookBody);
        List<Integer> statuses = results.stream().map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses).contains(200);
        assertThat(statuses).anyMatch(s -> s == 201 || s == 409);

        long confirmedOverlapping =
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*)
                        FROM appointment
                        WHERE status = 'CONFIRMED'
                          AND technician_id = ?
                          AND service_bay_id = ?
                          AND start_at <= ?::timestamptz
                          AND end_at > ?::timestamptz
                        """,
                        Long.class,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1,
                        SLOT,
                        SLOT);
        assertThat(confirmedOverlapping).isLessThanOrEqualTo(1);

        long after = AppointmentAssertions.appointmentCount(jdbcTemplate);
        assertThat(after).isBetween(before + 1, before + 2);
    }

    private List<MvcResult> parallelCancelAndBook(UUID appointmentId, String bookBody) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> cancel =
                    pool.submit(() -> runParallelCancel(mockMvc, appointmentId, ready, start));
            Future<MvcResult> book =
                    pool.submit(() -> runParallelBook(mockMvc, bookBody, ready, start));
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            results.add(cancel.get(60, TimeUnit.SECONDS));
            results.add(book.get(60, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static MvcResult runParallelCancel(
            MockMvc mockMvc, UUID appointmentId, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        start.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(
                        post(BookingTestSupport.cancelPath(appointmentId))
                                .header("Authorization", "Bearer " + BookingTestSupport.bearerForCustomer(DemoIds.CUSTOMER)))
                .andReturn();
    }

    private static MvcResult runParallelBook(
            MockMvc mockMvc, String body, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andReturn();
    }

    private UUID bookExplicitAt(String startTime) throws Exception {
        String body =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        startTime,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);
        MvcResult result =
                mockMvc.perform(
                                post(BookingTestSupport.bookingPath())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
    }
}