package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

/** FR-010c F2-23: parallel POSTs with the same Idempotency-Key and body yield at most one appointment row. */
@AutoConfigureMockMvc
class BookingIdempotencyConcurrentIT extends AbstractIntegrationTest {

    private static final String IDEM_KEY = "demo-book-concurrent-031";
    private static final String START = "2030-08-15T10:00:00Z";
    private static final int PARALLEL_ATTEMPTS = 4;

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void parallelPostsWithSameIdempotencyKeyAllReplay201WithOneRow() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String body =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        START);

        List<MvcResult> results = parallelBookWithKey(body, IDEM_KEY);

        assertThat(results).hasSize(PARALLEL_ATTEMPTS);
        assertThat(results.stream().map(r -> r.getResponse().getStatus()).distinct())
                .containsExactly(201);

        Set<String> appointmentIds = new HashSet<>();
        for (MvcResult result : results) {
            String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
            appointmentIds.add(id);
        }
        assertThat(appointmentIds).hasSize(1);

        AppointmentAssertions.assertNoExtraAppointmentRows(jdbcTemplate, before + 1);
    }

    private List<MvcResult> parallelBookWithKey(String body, String idempotencyKey) throws Exception {
        CountDownLatch ready = new CountDownLatch(PARALLEL_ATTEMPTS);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_ATTEMPTS);
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int i = 0; i < PARALLEL_ATTEMPTS; i++) {
                futures.add(
                        pool.submit(
                                () ->
                                        runParallelPost(
                                                mockMvc,
                                                body,
                                                idempotencyKey,
                                                ready,
                                                start)));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static MvcResult runParallelPost(
            MockMvc mockMvc,
            String body,
            String idempotencyKey,
            CountDownLatch ready,
            CountDownLatch start)
            throws Exception {
        ready.countDown();
        start.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Idempotency-Key", idempotencyKey))
                .andReturn();
    }
}