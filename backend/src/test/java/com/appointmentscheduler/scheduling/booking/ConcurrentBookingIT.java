package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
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

/**
 * SC-002, SC-006: concurrent book attempts yield one winner and one conflict; loser leaves no partial row (T118).
 */
@AutoConfigureMockMvc
class ConcurrentBookingIT extends AbstractIntegrationTest {

    private static final String SLOT_AUTO_ASSIGN = "2030-07-01T10:00:00Z";
    private static final String SLOT_SHARED_TECH = "2030-07-01T11:00:00Z";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void parallelAutoAssignSameStartTimeOneCreatedOneConflict() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String bodyA =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT_AUTO_ASSIGN);
        String bodyB =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE_2,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT_AUTO_ASSIGN);

        List<MvcResult> results = parallelBook(bodyA, bodyB);
        assertConcurrentAutoAssign(results, before);
    }

    @Test
    void parallelExplicitPairsSharingTechnicianOneCreatedOneConflict() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String bodyA =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT_SHARED_TECH,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_1);
        String bodyB =
                BookingTestSupport.explicitPairJson(
                        DemoIds.VEHICLE_2,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        SLOT_SHARED_TECH,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_2);

        List<MvcResult> results = parallelBook(bodyA, bodyB);
        assertConcurrentWinnerAndLoser(results, before);
    }

    private void assertConcurrentAutoAssign(List<MvcResult> results, long countBefore) throws Exception {
        long created =
                results.stream().filter(r -> r.getResponse().getStatus() == 201).count();
        assertThat(created).isBetween(1L, 2L);
        assertThat(results.stream().map(r -> r.getResponse().getStatus()).filter(s -> s == 409).count())
                .isEqualTo(2 - created);
        long expectedRows = countBefore + created;
        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, expectedRows);
    }

    private void assertConcurrentWinnerAndLoser(List<MvcResult> results, long countBefore)
            throws Exception {
        List<Integer> statuses =
                results.stream().map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);

        MvcResult loser =
                results.stream()
                        .filter(r -> r.getResponse().getStatus() == 409)
                        .findFirst()
                        .orElseThrow();
        String conflictCode =
                JsonPath.read(loser.getResponse().getContentAsString(), "$.code");
        assertThat(conflictCode).isEqualTo("BOOKING_CONFLICT");

        results.stream()
                .filter(r -> r.getResponse().getStatus() == 201)
                .findFirst()
                .orElseThrow();

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, countBefore + 1);
    }

    private List<MvcResult> parallelBook(String bodyA, String bodyB) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first =
                    pool.submit(() -> runParallelPost(mockMvc, bodyA, ready, start));
            Future<MvcResult> second =
                    pool.submit(() -> runParallelPost(mockMvc, bodyB, ready, start));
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

    private static MvcResult runParallelPost(
            MockMvc mockMvc, String body, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        start.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andReturn();
    }
}