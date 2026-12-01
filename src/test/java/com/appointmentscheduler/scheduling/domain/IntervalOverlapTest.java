package com.appointmentscheduler.scheduling.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Half-open {@code [start, end)} overlap (FR-007, FR-008, slice S10). */
class IntervalOverlapTest {

    private static final Instant T0 = Instant.parse("2026-06-01T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-06-01T11:00:00Z");
    private static final Instant T2 = Instant.parse("2026-06-01T12:00:00Z");
    private static final Instant T3 = Instant.parse("2026-06-01T13:00:00Z");

    @Test
    void interiorOverlap_returnsTrue() {
        assertTrue(IntervalOverlap.overlaps(T0, T2, T1, T3));
        assertTrue(IntervalOverlap.overlaps(T1, T3, T0, T2));
    }

    @Test
    void identicalIntervals_overlap() {
        assertTrue(IntervalOverlap.overlaps(T0, T2, T0, T2));
    }

    @Test
    void oneContainedInOther_overlaps() {
        assertTrue(IntervalOverlap.overlaps(T0, T3, T1, T2));
    }

    @Test
    void adjacentTouchingEndStart_doesNotOverlap() {
        assertFalse(IntervalOverlap.overlaps(T0, T1, T1, T2));
        assertFalse(IntervalOverlap.overlaps(T1, T2, T0, T1));
    }

    @Test
    void separatedIntervals_doNotOverlap() {
        assertFalse(IntervalOverlap.overlaps(T0, T1, T2, T3));
        assertFalse(IntervalOverlap.overlaps(T2, T3, T0, T1));
    }

    @Test
    void zeroLengthWindowAtTouchPoint_doesNotOverlap() {
        Instant point = T1;
        assertFalse(IntervalOverlap.overlaps(T0, point, point, T2));
    }

    @Test
    void serviceIntervalOverload_matchesInstantPredicate() {
        ServiceInterval left = new ServiceInterval(T0, T2);
        ServiceInterval right = new ServiceInterval(T1, T3);
        ServiceInterval adjacent = new ServiceInterval(T2, T3);

        assertTrue(IntervalOverlap.overlaps(left, right));
        assertFalse(IntervalOverlap.overlaps(left, adjacent));
    }
}