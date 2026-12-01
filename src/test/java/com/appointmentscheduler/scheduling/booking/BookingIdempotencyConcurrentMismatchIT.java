package com.appointmentscheduler.scheduling.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.AppointmentAssertions;
import com.appointmentscheduler.support.BookingTestSupport;
import com.appointmentscheduler.support.DemoIds;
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

/** FR-010c: same key with different bodies in parallel must not create two appointments. */
@AutoConfigureMockMvc
class BookingIdempotencyConcurrentMismatchIT extends AbstractIntegrationTest {

    private static final String IDEM_KEY = "demo-book-concurrent-mismatch-032";

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void parallelPostsSameKeyDifferentBodiesYieldOneAppointmentAndOneReusedKey() throws Exception {
        long before = AppointmentAssertions.appointmentCount(jdbcTemplate);
        String bodyT1 =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        "2030-08-20T10:00:00Z");
        String bodyT2 =
                BookingTestSupport.autoAssignJson(
                        DemoIds.VEHICLE,
                        DemoIds.SERVICE_TYPE_OIL,
                        DemoIds.DEALERSHIP,
                        "2030-08-20T11:00:00Z");

        List<MvcResult> results = parallelBookTwoBodies(bodyT1, bodyT2);

        long after = AppointmentAssertions.appointmentCount(jdbcTemplate);
        assertThat(after).isEqualTo(before + 1);

        List<Integer> statuses = results.stream().map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses).contains(201);
        assertThat(statuses.stream().filter(s -> s == 400).count()).isGreaterThanOrEqualTo(1);
    }

    private List<MvcResult> parallelBookTwoBodies(String bodyT1, String bodyT2) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first =
                    pool.submit(() -> runParallelPost(mockMvc, bodyT1, ready, start));
            Future<MvcResult> second =
                    pool.submit(() -> runParallelPost(mockMvc, bodyT2, ready, start));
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
            MockMvc mockMvc, String body, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await(30, TimeUnit.SECONDS);
        return mockMvc.perform(
                        post(BookingTestSupport.bookingPath())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                                .header("Idempotency-Key", IDEM_KEY))
                .andReturn();
    }
}