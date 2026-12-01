package com.appointmentscheduler.scheduling.domain;

import java.time.Instant;

/** Half-open {@code [start, end)} overlap predicate (FR-007, FR-008). */
public final class IntervalOverlap {

    private IntervalOverlap() {}

    public static boolean overlaps(Instant leftStart, Instant leftEnd, Instant rightStart, Instant rightEnd) {
        return leftStart.isBefore(rightEnd) && leftEnd.isAfter(rightStart);
    }

    public static boolean overlaps(ServiceInterval left, ServiceInterval right) {
        return overlaps(left.start(), left.end(), right.start(), right.end());
    }
}