package com.appointmentscheduler.scheduling.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConfirmedResourceScheduleTest {

    private static final UUID TECHNICIAN = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BAY = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void overlappingBooking_marksTechnicianAndBayOccupied() {
        Instant bookedStart = Instant.parse("2030-01-01T10:00:00Z");
        Instant bookedEnd = Instant.parse("2030-01-01T11:00:00Z");
        SchedulingPolicy policy = SchedulingPolicy.withTurnoverMinutes(0);
        ConfirmedResourceSchedule schedule =
                ConfirmedResourceSchedule.index(
                        List.of(
                                new ConfirmedResourceSchedule.ConfirmedBookingInterval(
                                        TECHNICIAN,
                                        BAY,
                                        new ServiceInterval(bookedStart, bookedEnd))),
                        policy);

        assertTrue(
                schedule.technicianOccupied(
                        TECHNICIAN,
                        Instant.parse("2030-01-01T10:30:00Z"),
                        Instant.parse("2030-01-01T11:30:00Z")));
        assertTrue(
                schedule.serviceBayOccupied(
                        BAY,
                        Instant.parse("2030-01-01T09:30:00Z"),
                        Instant.parse("2030-01-01T10:30:00Z")));
    }

    @Test
    void adjacentHalfOpenIntervals_doNotOverlap() {
        SchedulingPolicy policy = SchedulingPolicy.withTurnoverMinutes(0);
        ConfirmedResourceSchedule schedule =
                ConfirmedResourceSchedule.index(
                        List.of(
                                new ConfirmedResourceSchedule.ConfirmedBookingInterval(
                                        TECHNICIAN,
                                        BAY,
                                        new ServiceInterval(
                                                Instant.parse("2030-01-01T10:00:00Z"),
                                                Instant.parse("2030-01-01T11:00:00Z")))),
                        policy);

        assertFalse(
                schedule.technicianOccupied(
                        TECHNICIAN,
                        Instant.parse("2030-01-01T11:00:00Z"),
                        Instant.parse("2030-01-01T12:00:00Z")));
    }
}