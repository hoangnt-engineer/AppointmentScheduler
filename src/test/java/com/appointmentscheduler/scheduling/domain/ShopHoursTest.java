package com.appointmentscheduler.scheduling.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShopHoursTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");

  private static final ShopHours WEEKDAYS_8_TO_5 =
            ShopHours.of(
                    List.of(new ShopHours.DailyWindow((short) 1, LocalTime.of(8, 0), LocalTime.of(17, 0))));

    @Test
    void containsEntireInterval_withinWindow_returnsTrue() {
        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(
                        java.time.Instant.parse("2030-01-07T08:00:00Z"), 60);

        assertTrue(WEEKDAYS_8_TO_5.containsEntireInterval(LONDON, interval));
    }

    @Test
    void containsEntireInterval_beforeOpen_returnsFalse() {
        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(
                        java.time.Instant.parse("2030-01-07T07:30:00Z"), 60);

        assertFalse(WEEKDAYS_8_TO_5.containsEntireInterval(LONDON, interval));
    }

    @Test
    void containsEntireInterval_endingAfterClose_returnsFalse() {
        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(
                        java.time.Instant.parse("2030-01-07T16:30:00Z"), 60);

        assertFalse(WEEKDAYS_8_TO_5.containsEntireInterval(LONDON, interval));
    }

    @Test
    void containsEntireInterval_closedDay_returnsFalse() {
        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(
                        java.time.Instant.parse("2030-01-12T10:00:00Z"), 60);

        assertFalse(WEEKDAYS_8_TO_5.containsEntireInterval(LONDON, interval));
    }
}