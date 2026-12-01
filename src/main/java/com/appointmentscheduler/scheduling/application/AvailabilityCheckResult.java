package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Instant;
import java.util.UUID;

/** Result of checking a single start time for bookability. */
public record AvailabilityCheckResult(
        boolean bookable, Instant startTime, Instant endTime, UUID technicianId, UUID serviceBayId) {

    public static AvailabilityCheckResult bookable(ServiceInterval interval, TechnicianBayPair resourcePair) {
        return new AvailabilityCheckResult(
                true,
                interval.start(),
                interval.end(),
                resourcePair.technicianId(),
                resourcePair.serviceBayId());
    }

    public static AvailabilityCheckResult notBookable() {
        return new AvailabilityCheckResult(false, null, null, null, null);
    }
}