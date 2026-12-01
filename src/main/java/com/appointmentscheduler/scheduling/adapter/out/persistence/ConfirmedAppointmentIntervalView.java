package com.appointmentscheduler.scheduling.adapter.out.persistence;

import java.time.Instant;
import java.util.UUID;

/** Read-only appointment interval row for availability preloading. */
public interface ConfirmedAppointmentIntervalView {

    UUID getTechnicianId();

    UUID getServiceBayId();

    Instant getStartAt();

    Instant getEndAt();
}