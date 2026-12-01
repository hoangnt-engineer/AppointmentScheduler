package com.appointmentscheduler.support;

import java.util.UUID;

/** Shared availability query paths and sample windows for US2 integration tests. */
public final class AvailabilityTestSupport {

    /** Short UTC window for range queries (within 31-day cap). */
    public static final String RANGE_FROM = "2030-08-01T00:00:00Z";

    public static final String RANGE_TO = "2030-08-07T23:59:59Z";

    /** Isolated start time for single-slot checks. */
    public static final String CHECK_START_TIME = "2030-08-02T10:00:00Z";

    /** From/to span greater than 31 days (range limit / F1-5). */
    public static final String WIDE_RANGE_FROM = "2030-01-01T00:00:00Z";

    public static final String WIDE_RANGE_TO = "2030-03-15T00:00:00Z";

    private AvailabilityTestSupport() {}

    public static String rangePath(UUID dealershipId) {
        return "/api/v1/dealerships/" + dealershipId + "/availability";
    }

    public static String checkPath(UUID dealershipId) {
        return "/api/v1/dealerships/" + dealershipId + "/availability/check";
    }
}