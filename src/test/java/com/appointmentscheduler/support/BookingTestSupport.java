package com.appointmentscheduler.support;

import java.util.UUID;

/** Shared booking request payloads and times for US1 integration tests. */
public final class BookingTestSupport {

    /** Future UTC slot unlikely to overlap seed or parallel tests. */
    public static final String DEMO_START_TIME = "2030-06-15T10:00:00Z";

    private static final String BOOKING_PATH = "/api/v1/appointments";

    private BookingTestSupport() {}

    public static String bookingPath() {
        return BOOKING_PATH;
    }

    public static String autoAssignJson(
            UUID vehicleId, UUID serviceTypeId, UUID dealershipId, String startTime) {
        return """
                {
                  "vehicleId": "%s",
                  "serviceTypeId": "%s",
                  "dealershipId": "%s",
                  "startTime": "%s"
                }
                """
                .formatted(vehicleId, serviceTypeId, dealershipId, startTime);
    }

    public static String explicitPairJson(
            UUID vehicleId,
            UUID serviceTypeId,
            UUID dealershipId,
            String startTime,
            UUID technicianId,
            UUID serviceBayId) {
        return """
                {
                  "vehicleId": "%s",
                  "serviceTypeId": "%s",
                  "dealershipId": "%s",
                  "startTime": "%s",
                  "technicianId": "%s",
                  "serviceBayId": "%s"
                }
                """
                .formatted(vehicleId, serviceTypeId, dealershipId, startTime, technicianId, serviceBayId);
    }

    public static String partialTechnicianOnlyJson(
            UUID vehicleId, UUID serviceTypeId, UUID dealershipId, String startTime, UUID technicianId) {
        return """
                {
                  "vehicleId": "%s",
                  "serviceTypeId": "%s",
                  "dealershipId": "%s",
                  "startTime": "%s",
                  "technicianId": "%s"
                }
                """
                .formatted(vehicleId, serviceTypeId, dealershipId, startTime, technicianId);
    }

    public static String partialBayOnlyJson(
            UUID vehicleId, UUID serviceTypeId, UUID dealershipId, String startTime, UUID serviceBayId) {
        return """
                {
                  "vehicleId": "%s",
                  "serviceTypeId": "%s",
                  "dealershipId": "%s",
                  "startTime": "%s",
                  "serviceBayId": "%s"
                }
                """
                .formatted(vehicleId, serviceTypeId, dealershipId, startTime, serviceBayId);
    }
}