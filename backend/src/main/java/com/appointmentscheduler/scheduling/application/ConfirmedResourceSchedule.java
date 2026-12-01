package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.domain.IntervalOverlap;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/** In-memory confirmed bookings for technicians and bays over one time window (availability hot path). */
public final class ConfirmedResourceSchedule {

    private static final ConfirmedResourceSchedule EMPTY =
            new ConfirmedResourceSchedule(Map.of(), Map.of(), SchedulingPolicy.withTurnoverMinutes(0));

    private final Map<UUID, List<ServiceInterval>> intervalsByTechnicianId;
    private final Map<UUID, List<ServiceInterval>> intervalsByServiceBayId;
    private final SchedulingPolicy schedulingPolicy;

    ConfirmedResourceSchedule(
            Map<UUID, List<ServiceInterval>> intervalsByTechnicianId,
            Map<UUID, List<ServiceInterval>> intervalsByServiceBayId,
            SchedulingPolicy schedulingPolicy) {
        this.intervalsByTechnicianId = copyIntervalMap(intervalsByTechnicianId);
        this.intervalsByServiceBayId = copyIntervalMap(intervalsByServiceBayId);
        this.schedulingPolicy = Objects.requireNonNull(schedulingPolicy, "schedulingPolicy");
    }

    private static Map<UUID, List<ServiceInterval>> copyIntervalMap(Map<UUID, List<ServiceInterval>> source) {
        return source.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
    }

    static ConfirmedResourceSchedule empty(SchedulingPolicy schedulingPolicy) {
        if (schedulingPolicy.turnoverMinutes() == 0) {
            return EMPTY;
        }
        return new ConfirmedResourceSchedule(Map.of(), Map.of(), schedulingPolicy);
    }

    static ConfirmedResourceSchedule index(
            List<ConfirmedBookingInterval> confirmedBookings, SchedulingPolicy schedulingPolicy) {
        Objects.requireNonNull(confirmedBookings, "confirmedBookings");
        Objects.requireNonNull(schedulingPolicy, "schedulingPolicy");
        if (confirmedBookings.isEmpty()) {
            return empty(schedulingPolicy);
        }

        Map<UUID, List<ServiceInterval>> byTechnician = new HashMap<>();
        Map<UUID, List<ServiceInterval>> byBay = new HashMap<>();
        for (ConfirmedBookingInterval booking : confirmedBookings) {
            ServiceInterval interval = booking.interval();
            byTechnician
                    .computeIfAbsent(booking.technicianId(), ignored -> new ArrayList<>())
                    .add(interval);
            byBay.computeIfAbsent(booking.serviceBayId(), ignored -> new ArrayList<>()).add(interval);
        }
        return new ConfirmedResourceSchedule(byTechnician, byBay, schedulingPolicy);
    }

    boolean technicianOccupied(UUID technicianId, Instant startAt, Instant endAt) {
        return resourceOccupied(intervalsByTechnicianId.get(technicianId), startAt, endAt);
    }

    boolean serviceBayOccupied(UUID serviceBayId, Instant startAt, Instant endAt) {
        return resourceOccupied(intervalsByServiceBayId.get(serviceBayId), startAt, endAt);
    }

    /** Higher score = busier resource (used for least-loaded auto-assign). */
    int workloadScore(UUID technicianId, UUID serviceBayId) {
        int techJobs = intervalsByTechnicianId.getOrDefault(technicianId, List.of()).size();
        int bayJobs = intervalsByServiceBayId.getOrDefault(serviceBayId, List.of()).size();
        return techJobs + bayJobs;
    }

    private boolean resourceOccupied(List<ServiceInterval> booked, Instant startAt, Instant endAt) {
        if (booked == null || booked.isEmpty()) {
            return false;
        }
        for (ServiceInterval interval : booked) {
            ServiceInterval busy = schedulingPolicy.effectiveBusyInterval(interval);
            if (IntervalOverlap.overlaps(startAt, endAt, busy.start(), busy.end())) {
                return true;
            }
        }
        return false;
    }

    record ConfirmedBookingInterval(UUID technicianId, UUID serviceBayId, ServiceInterval interval) {}
}