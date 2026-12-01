package com.appointmentscheduler.scheduling.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.DemoIds;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** V4 exclusion constraints reject overlapping CONFIRMED rows at the database. */
class ExclusionConstraintIT extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void overlappingConfirmedTechnicianRangeRejectedByDatabase() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        insertConfirmed(first, DemoIds.TECHNICIAN_1, DemoIds.BAY_1, DemoIds.VEHICLE, "2036-01-10T10:00:00Z", "2036-01-10T11:00:00Z");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertConfirmed(
                        second,
                        DemoIds.TECHNICIAN_1,
                        DemoIds.BAY_2,
                        DemoIds.VEHICLE_2,
                        "2036-01-10T10:30:00Z",
                        "2036-01-10T11:30:00Z"));
    }

    @Test
    void btreeGistExtensionPresent() {
        Boolean installed =
                jdbcTemplate.queryForObject(
                        """
                        SELECT EXISTS(
                          SELECT 1 FROM pg_extension WHERE extname = 'btree_gist'
                        )
                        """,
                        Boolean.class);
        assertThat(installed).isTrue();
    }

    private void insertConfirmed(
            UUID id,
            UUID technicianId,
            UUID bayId,
            UUID vehicleId,
            String start,
            String end) {
        jdbcTemplate.update(
                """
                INSERT INTO appointment (
                  id, customer_id, vehicle_id, dealership_id, service_type_id,
                  technician_id, service_bay_id, start_at, end_at, status
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz, 'CONFIRMED')
                """,
                id,
                DemoIds.CUSTOMER,
                vehicleId,
                DemoIds.DEALERSHIP,
                DemoIds.SERVICE_TYPE_OIL,
                technicianId,
                bayId,
                start,
                end);
    }
}