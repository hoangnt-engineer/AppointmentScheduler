package com.appointmentscheduler.scheduling.domain;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Weekly local open/close windows for a dealership (FR-024). {@code dayOfWeek} is ISO-8601 Monday=1 … Sunday=7.
 */
public final class ShopHours {

    public record DailyWindow(short dayOfWeek, LocalTime opensAt, LocalTime closesAt) {
        public DailyWindow {
            Objects.requireNonNull(opensAt, "opensAt");
            Objects.requireNonNull(closesAt, "closesAt");
            if (dayOfWeek < 1 || dayOfWeek > 7) {
                throw new IllegalArgumentException("dayOfWeek must be between 1 and 7");
            }
        }

        /** Maps DB rows; validates window shape expected from Flyway seed and constraints. */
        public static DailyWindow fromPersistence(short dayOfWeek, LocalTime opensAt, LocalTime closesAt) {
            Objects.requireNonNull(opensAt, "opensAt");
            Objects.requireNonNull(closesAt, "closesAt");
            if (!closesAt.isAfter(opensAt)) {
                throw new IllegalStateException(
                        "Invalid opening hours for day "
                                + dayOfWeek
                                + " (opens="
                                + opensAt
                                + ", closes="
                                + closesAt
                                + ")");
            }
            return new DailyWindow(dayOfWeek, opensAt, closesAt);
        }
    }

    private final Map<Short, DailyWindow> windowsByDay;

    private ShopHours(Map<Short, DailyWindow> windowsByDay) {
        this.windowsByDay = Collections.unmodifiableMap(windowsByDay);
    }

    public static ShopHours of(List<DailyWindow> windows) {
        Objects.requireNonNull(windows, "windows");
        Map<Short, DailyWindow> byDay = new HashMap<>();
        for (DailyWindow window : windows) {
            byDay.put(window.dayOfWeek(), window);
        }
        return new ShopHours(byDay);
    }

    public static ShopHours empty() {
        return new ShopHours(Map.of());
    }

    /**
     * True when the entire half-open {@code interval} lies within the open window for its single local calendar day
     * in {@code zoneId}.
     */
    public boolean containsEntireInterval(ZoneId zoneId, ServiceInterval interval) {
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(interval, "interval");

        ZonedDateTime start = interval.start().atZone(zoneId);
        ZonedDateTime end = interval.end().atZone(zoneId);

        // Single-calendar-day services only; intervals crossing local midnight are rejected (long jobs need split).
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            return false;
        }

        DailyWindow window = windowsByDay.get((short) start.getDayOfWeek().getValue());
        if (window == null) {
            return false;
        }

        LocalTime startTime = start.toLocalTime();
        LocalTime endTime = end.toLocalTime();
        return !startTime.isBefore(window.opensAt()) && !endTime.isAfter(window.closesAt());
    }
}