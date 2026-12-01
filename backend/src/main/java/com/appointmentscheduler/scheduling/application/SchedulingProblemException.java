package com.appointmentscheduler.scheduling.application;

import org.springframework.http.HttpStatus;

/** Domain-level booking failure mapped to RFC 7807 in the web adapter. */
public class SchedulingProblemException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public SchedulingProblemException(HttpStatus status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public static SchedulingProblemException validationError(String detail) {
        return new SchedulingProblemException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail);
    }

    public static SchedulingProblemException resourceUnavailable(String detail) {
        return new SchedulingProblemException(HttpStatus.CONFLICT, "RESOURCE_UNAVAILABLE", detail);
    }

    public static SchedulingProblemException bookingConflict(String detail) {
        return new SchedulingProblemException(HttpStatus.CONFLICT, "BOOKING_CONFLICT", detail);
    }

    public static SchedulingProblemException idempotencyKeyReused(String detail) {
        return new SchedulingProblemException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REUSED", detail);
    }

    public static SchedulingProblemException rangeTooWide(String detail) {
        return new SchedulingProblemException(HttpStatus.BAD_REQUEST, "RANGE_TOO_WIDE", detail);
    }

    public static SchedulingProblemException notFound(String detail) {
        return new SchedulingProblemException(HttpStatus.NOT_FOUND, "NOT_FOUND", detail);
    }

    public static SchedulingProblemException accessDenied(String detail) {
        return new SchedulingProblemException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", detail);
    }

    public static SchedulingProblemException appointmentNotConfirmable(String detail) {
        return new SchedulingProblemException(HttpStatus.CONFLICT, "APPOINTMENT_NOT_CONFIRMABLE", detail);
    }
}