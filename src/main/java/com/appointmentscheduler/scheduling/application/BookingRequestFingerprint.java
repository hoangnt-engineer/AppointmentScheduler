package com.appointmentscheduler.scheduling.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

/** Canonical booking body fingerprint (data-model § booking_idempotency, FR-010c). */
public final class BookingRequestFingerprint {

    private BookingRequestFingerprint() {}

    public static String sha256Hex(BookAppointmentCommand command) {
        return sha256Hex(toCanonicalJson(command));
    }

    static String toCanonicalJson(BookAppointmentCommand command) {
        StringBuilder json = new StringBuilder(256);
        json.append('{');
        boolean first = true;
        first = appendUuid(json, first, "customerId", command.customerId());
        first = appendUuid(json, first, "dealershipId", command.dealershipId());
        first = appendUuid(json, first, "serviceTypeId", command.serviceTypeId());
        first = appendUuid(json, first, "serviceBayId", command.serviceBayId());
        first = appendInstant(json, first, "startTime", command.startTime());
        first = appendUuid(json, first, "technicianId", command.technicianId());
        appendUuid(json, first, "vehicleId", command.vehicleId());
        json.append('}');
        return json.toString();
    }

    private static boolean appendUuid(StringBuilder json, boolean first, String key, UUID value) {
        if (value == null) {
            return first;
        }
        if (!first) {
            json.append(',');
        }
        json.append('"').append(key).append("\":\"").append(value).append('"');
        return false;
    }

    private static boolean appendInstant(StringBuilder json, boolean first, String key, Instant value) {
        if (!first) {
            json.append(',');
        }
        json.append('"').append(key).append("\":\"").append(value.toString()).append('"');
        return false;
    }

    private static String sha256Hex(String canonicalUtf8Json) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonicalUtf8Json.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}