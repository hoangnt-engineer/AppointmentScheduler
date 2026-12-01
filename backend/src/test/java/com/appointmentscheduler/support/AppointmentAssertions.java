package com.appointmentscheduler.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Row-count assertions proving a failed booking leaves no partial appointment row.
 * Used by booking validation, concurrency, and stale-check integration tests.
 */
public final class AppointmentAssertions {

    private AppointmentAssertions() {
    }

    public static long appointmentCount(JdbcTemplate jdbcTemplate) {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM appointment", Long.class);
        return count == null ? 0L : count;
    }

    public static void assertNoExtraAppointmentRows(JdbcTemplate jdbcTemplate, long countBefore) {
        assertThat(appointmentCount(jdbcTemplate)).isEqualTo(countBefore);
    }
}
