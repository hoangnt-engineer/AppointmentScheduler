package com.appointmentscheduler.scheduling.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.ShopHours;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SchedulingPolicyHoursTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final ShopHours WEEKDAYS =
            ShopHours.of(
                    List.of(
                            new ShopHours.DailyWindow((short) 1, LocalTime.of(8, 0), LocalTime.of(17, 0)),
                            new ShopHours.DailyWindow((short) 2, LocalTime.of(8, 0), LocalTime.of(17, 0))));

    private SchedulingPolicy policy;

    @BeforeEach
    void setUp() {
        policy = SchedulingPolicy.withTurnoverAndOpeningHours(0, true);
    }

    @Test
    void effectiveBusyInterval_zeroTurnover_unchanged() {
        ServiceInterval booked =
                new ServiceInterval(Instant.parse("2030-01-07T08:00:00Z"), Instant.parse("2030-01-07T09:00:00Z"));

        ServiceInterval busy = policy.effectiveBusyInterval(booked);

        assertTrue(busy.end().equals(booked.end()));
    }

    @Test
    void effectiveBusyInterval_extendsEndByTurnover() {
        SchedulingPolicy withTurnover = SchedulingPolicy.withTurnoverMinutes(15);
        ServiceInterval booked =
                new ServiceInterval(Instant.parse("2030-01-07T08:00:00Z"), Instant.parse("2030-01-07T09:00:00Z"));

        ServiceInterval busy = withTurnover.effectiveBusyInterval(booked);

        assertTrue(busy.end().equals(Instant.parse("2030-01-07T09:15:00Z")));
    }

    @Test
    void isIntervalWithinShopHours_delegatesToShopHours() {
        ServiceInterval inHours =
                ServiceInterval.fromStartAndDurationMinutes(Instant.parse("2030-01-07T08:00:00Z"), 60);
        ServiceInterval outOfHours =
                ServiceInterval.fromStartAndDurationMinutes(Instant.parse("2030-01-07T07:30:00Z"), 60);

        assertTrue(policy.isIntervalWithinShopHours(LONDON, WEEKDAYS, inHours));
        assertFalse(policy.isIntervalWithinShopHours(LONDON, WEEKDAYS, outOfHours));
    }

    @Test
    void intervalsOverlap_adjacentTouch_allowedWithZeroTurnover() {
        ServiceInterval existing =
                new ServiceInterval(Instant.parse("2030-01-07T08:00:00Z"), Instant.parse("2030-01-07T09:00:00Z"));
        ServiceInterval candidate =
                new ServiceInterval(Instant.parse("2030-01-07T09:00:00Z"), Instant.parse("2030-01-07T10:00:00Z"));

        assertFalse(policy.intervalsOverlap(existing, candidate));
    }

    @Test
    void intervalsOverlap_turnoverBlocksAdjacentStart() {
        SchedulingPolicy withTurnover = SchedulingPolicy.withTurnoverMinutes(15);
        ServiceInterval existing =
                new ServiceInterval(Instant.parse("2030-01-07T08:00:00Z"), Instant.parse("2030-01-07T09:00:00Z"));
        ServiceInterval candidate =
                new ServiceInterval(Instant.parse("2030-01-07T09:00:00Z"), Instant.parse("2030-01-07T10:00:00Z"));

        assertTrue(
                withTurnover
                        .intervalsOverlap(withTurnover.effectiveBusyInterval(existing), candidate));
    }
}