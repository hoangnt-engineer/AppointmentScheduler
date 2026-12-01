package com.appointmentscheduler.scheduling.application;

import java.time.Instant;
import java.util.UUID;

public record RescheduleAppointmentCommand(
        UUID appointmentId, Instant startTime, UUID technicianId, UUID serviceBayId) {}