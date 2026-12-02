package com.appointmentscheduler.scheduling.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.appointmentscheduler.support.AbstractIntegrationTest;
import com.appointmentscheduler.support.DemoIds;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * SK-08: Flyway migrations apply schema and demo seed with skill-gated scheduling data.
 */
class FlywayMigrationIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void seedHasAtLeastTwoTechniciansForDemoDealership() {
        Long count =
                jdbcTemplate.queryForObject(
                        """
                        SELECT count(*) FROM technician
                        WHERE dealership_id = ?
                        """,
                        Long.class,
                        DemoIds.DEALERSHIP);

        assertThat(count).isGreaterThanOrEqualTo(2);
    }

    @Test
    void seedLinksServiceTypesToRequiredSkills() {
        List<UUID> serviceTypeIds =
                jdbcTemplate.query(
                        """
                        SELECT service_type_id FROM service_type_skill
                        WHERE skill_id = ?
                        """,
                        (rs, rowNum) -> UUID.fromString(rs.getString("service_type_id")),
                        DemoIds.SKILL_DIESEL);

        assertThat(serviceTypeIds).containsExactly(DemoIds.SERVICE_TYPE_DIESEL);

        Long linkCount =
                jdbcTemplate.queryForObject("SELECT count(*) FROM service_type_skill", Long.class);
        assertThat(linkCount).isGreaterThanOrEqualTo(2);
    }

    @Test
    void skillGatedServiceRequiresSkillNotHeldByEveryTechnician() {
        List<UUID> techsWithDiesel =
                jdbcTemplate.query(
                        """
                        SELECT technician_id FROM technician_skill
                        WHERE skill_id = ?
                        """,
                        (rs, rowNum) -> UUID.fromString(rs.getString("technician_id")),
                        DemoIds.SKILL_DIESEL);

        Long technicianCount =
                jdbcTemplate.queryForObject(
                        """
                        SELECT count(*) FROM technician
                        WHERE dealership_id = ?
                        """,
                        Long.class,
                        DemoIds.DEALERSHIP);

        assertThat(technicianCount).isGreaterThanOrEqualTo(2);
        assertThat(techsWithDiesel).containsExactly(DemoIds.TECHNICIAN_2);
        assertThat(techsWithDiesel).hasSizeLessThan(technicianCount.intValue());
    }

    @Test
    void v3SeedsWeekdayOpeningHoursForDemoDealership() {
        Long rowCount =
                jdbcTemplate.queryForObject(
                        """
                        SELECT count(*) FROM dealership_opening_hours
                        WHERE dealership_id = ?
                        """,
                        Long.class,
                        DemoIds.DEALERSHIP);
        assertThat(rowCount).isEqualTo(5);

        var bounds =
                jdbcTemplate.queryForMap(
                        """
                        SELECT min(opens_at) AS earliest_open, max(closes_at) AS latest_close
                        FROM dealership_opening_hours
                        WHERE dealership_id = ?
                        """,
                        DemoIds.DEALERSHIP);
        assertThat(bounds.get("earliest_open").toString()).startsWith("08:00");
        assertThat(bounds.get("latest_close").toString()).startsWith("17:00");
    }

    @Test
    void seedPopulatesTechnicianSkillMatrix() {
        Long rowCount = jdbcTemplate.queryForObject("SELECT count(*) FROM technician_skill", Long.class);
        assertThat(rowCount).isGreaterThanOrEqualTo(3);

        Long alphaSkills =
                jdbcTemplate.queryForObject(
                        """
                        SELECT count(*) FROM technician_skill
                        WHERE technician_id = ?
                        """,
                        Long.class,
                        DemoIds.TECHNICIAN_1);
        Long betaSkills =
                jdbcTemplate.queryForObject(
                        """
                        SELECT count(*) FROM technician_skill
                        WHERE technician_id = ?
                        """,
                        Long.class,
                        DemoIds.TECHNICIAN_2);

        assertThat(alphaSkills).isEqualTo(1);
        assertThat(betaSkills).isEqualTo(2);
    }

    @Test
    void v5AddsReadPathIndexesOnAppointment() {
        Integer customerIndex =
                jdbcTemplate.queryForObject(
                        """
                        SELECT 1 FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND tablename = 'appointment'
                          AND indexname = 'idx_appointment_customer_start'
                        """,
                        Integer.class);
        Integer dealershipIndex =
                jdbcTemplate.queryForObject(
                        """
                        SELECT 1 FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND tablename = 'appointment'
                          AND indexname = 'idx_appointment_dealership_confirmed_start'
                        """,
                        Integer.class);
        assertThat(customerIndex).isEqualTo(1);
        assertThat(dealershipIndex).isEqualTo(1);
    }
}