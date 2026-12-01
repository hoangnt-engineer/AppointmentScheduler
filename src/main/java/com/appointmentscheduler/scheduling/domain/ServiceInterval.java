package com.appointmentscheduler.scheduling.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Half-open {@code [start, end)} interval for a booked or candidate service slot (FR-002).
 */
public record ServiceInterval(Instant start, Instant end) {

    public ServiceInterval {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("end must be after start");
        }
    }

    public static ServiceInterval fromStartAndDurationMinutes(Instant start, int durationMinutes) {
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("durationMinutes must be positive");
        }
        return new ServiceInterval(start, start.plusSeconds(durationMinutes * 60L));
    }
}