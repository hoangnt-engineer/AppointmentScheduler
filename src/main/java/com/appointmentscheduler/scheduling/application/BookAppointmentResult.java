package com.appointmentscheduler.scheduling.application;

import java.util.Optional;

/** Booking outcome with JSON response body serialized once per request. */
public record BookAppointmentResult(Optional<BookedAppointment> appointment, String responseJson) {

    public static BookAppointmentResult created(BookedAppointment appointment, String responseJson) {
        return new BookAppointmentResult(Optional.of(appointment), responseJson);
    }

    public static BookAppointmentResult replay(String responseJson) {
        return new BookAppointmentResult(Optional.empty(), responseJson);
    }
}