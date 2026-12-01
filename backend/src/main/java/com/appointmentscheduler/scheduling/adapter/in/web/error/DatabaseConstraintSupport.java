package com.appointmentscheduler.scheduling.adapter.in.web.error;

import org.springframework.dao.DataIntegrityViolationException;

/** Maps Postgres exclusion / overlap violations to booking conflict semantics. */
public final class DatabaseConstraintSupport {

    private DatabaseConstraintSupport() {}

    public static boolean isBookingOverlapViolation(DataIntegrityViolationException exception) {
        if (exception == null) {
            return false;
        }
        Throwable cursor = exception;
        while (cursor != null) {
            String message = cursor.getMessage();
            if (message != null
                    && (message.contains("appointment_no_technician_overlap")
                            || message.contains("appointment_no_service_bay_overlap")
                            || message.contains("exclusion constraint")
                            || message.contains("violates exclusion constraint"))) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}