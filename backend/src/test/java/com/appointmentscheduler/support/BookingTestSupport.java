package com.appointmentscheduler.support;

import java.util.UUID;

/** Shared booking request payloads and times for US1 integration tests. */
public final class BookingTestSupport {

    /** Future UTC slot unlikely to overlap seed or parallel tests. */
    public static final String DEMO_START_TIME = "2030-06-15T10:00:00Z";

    private static final String BOOKING_PATH = "/api/v1/appointments";

    private BookingTestSupport() {}

    public static UUID customerIdForVehicle(UUID vehicleId) {
        if (DemoIds.VEHICLE.equals(vehicleId)) {
            return DemoIds.CUSTOMER;
        }
        if (DemoIds.VEHICLE_2.equals(vehicleId)) {
            return DemoIds.CUSTOMER_2;
        }
        throw new IllegalArgumentException("No demo customer for vehicle " + vehicleId);
    }

    public static String bearerForCustomer(UUID customerId) {
        try {
            return TestJwtTokens.validBearerWithCustomerId(customerId);
        } catch (Exception failure) {
            throw new IllegalStateException("Failed to sign test JWT", failure);
        }
    }

    public static String bearerForVehicle(UUID vehicleId) {
        return bearerForCustomer(customerIdForVehicle(vehicleId));
    }

    public static String bookingPath() {
        return BOOKING_PATH;
    }

    public static String appointmentPath(UUID appointmentId) {
        return BOOKING_PATH + "/" + appointmentId;
    }

    public static String cancelPath(UUID appointmentId) {
        return appointmentPath(appointmentId) + "/cancel";
    }

    public static String reschedulePath(UUID appointmentId) {
        return appointmentPath(appointmentId) + "/reschedule";
    }

    public static String rescheduleJson(String startTime) {
        return """
                {
                  "startTime": "%s"
                }
                """
                .formatted(startTime);
    }

    public static String rescheduleExplicitPairJson(
            String startTime, UUID technicianId, UUID serviceBayId) {
        return """
                {
                  "startTime": "%s",
                  "technicianId": "%s",
                  "serviceBayId": "%s"
                }
                """
                .formatted(startTime, technicianId, serviceBayId);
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