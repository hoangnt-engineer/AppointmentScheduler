package com.appointmentscheduler.scheduling.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Dealership-local-midnight-anchored slot stepping for availability range queries (plan § Time & availability
 * grid).
 */
public final class SlotGrid {

    private SlotGrid() {}

    /**
     * Returns candidate start instants where the full {@code durationMinutes} service fits in {@code [from, to)}.
     * First start is the smallest grid step on the UTC date of {@code from} that is {@code >= from}.
     */
    public static List<Instant> slotStarts(Instant from, Instant to, int durationMinutes) {
        return slotStarts(from, to, durationMinutes, ZoneOffset.UTC);
    }

    /**
     * Same as {@link #slotStarts(Instant, Instant, int)} but steps from local midnight in {@code zoneId}.
     */
    public static List<Instant> slotStarts(Instant from, Instant to, int durationMinutes, ZoneId zoneId) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(zoneId, "zoneId");
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("durationMinutes must be positive");
        }
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("from must be before to");
        }

        long stepSeconds = durationMinutes * 60L;
        Instant anchor = from.atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant();
        Instant cursor = anchor;
        while (cursor.isBefore(from)) {
            cursor = cursor.plusSeconds(stepSeconds);
        }

        List<Instant> starts = new ArrayList<>();
        while (cursor.isBefore(to)) {
            Instant end = cursor.plusSeconds(stepSeconds);
            if (!end.isAfter(to)) {
                starts.add(cursor);
            }
            cursor = cursor.plusSeconds(stepSeconds);
        }
        return starts;
    }
}