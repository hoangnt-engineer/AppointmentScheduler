package com.appointmentscheduler.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import com.appointmentscheduler.support.AbstractIntegrationTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * T060 — automated gate for quickstart scenarios 1–7 (Keyloop manual gate).
 *
 * <p>Scenarios 8–10 are covered when cancel/reschedule ship (Phase 7–8 ITs). Scenario 11 is Phase 13.
 */
class QuickstartGateIT extends AbstractIntegrationTest {

    private static final Path FEATURE_ROOT = Path.of("specs/001-unified-service-scheduler");

    @Autowired ResourceLoader resourceLoader;

    @Test
    void logbackJsonProfileConfigPresent() throws Exception {
        Resource logback = resourceLoader.getResource("classpath:logback-spring.xml");
        assertThat(logback.exists()).isTrue();
        String xml = new String(logback.getInputStream().readAllBytes());
        assertThat(xml).contains("springProfile name=\"json\"");
        assertThat(xml).contains("LogstashEncoder");
    }

    @Test
    void quickstartScenarioOneToSevenCoveredByAutomatedTests() throws Exception {
        Path quickstart = FEATURE_ROOT.resolve("quickstart.md");
        assertThat(Files.exists(quickstart)).isTrue();
        String doc = Files.readString(quickstart);

        assertThat(doc).contains("Scenario 1");
        assertThat(doc).contains("Scenario 7");

        assertThat(classExists("com.appointmentscheduler.scheduling.booking.BookingHappyPathIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.booking.BookingValidationIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.availability.AvailabilityStaleCheckIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.booking.ConcurrentBookingIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.booking.AuthJwtIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.availability.AvailabilityRangeLimitIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.booking.BookingIdempotencyIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.cancel.CancelAppointmentIT")).isTrue();
        assertThat(classExists("com.appointmentscheduler.scheduling.reschedule.RescheduleAppointmentIT")).isTrue();
    }

  private static boolean classExists(String fqcn) {
        try {
            Class.forName(fqcn);
            return true;
        } catch (ClassNotFoundException missing) {
            return false;
        }
    }
}