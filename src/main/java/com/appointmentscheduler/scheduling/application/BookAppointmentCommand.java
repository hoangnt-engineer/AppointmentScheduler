package com.appointmentscheduler.scheduling.application;

import java.time.Instant;
import java.util.UUID;

public record BookAppointmentCommand(
        UUID vehicleId,
        UUID serviceTypeId,
        UUID dealershipId,
        Instant startTime,
        UUID customerId,
        UUID technicianId,
        UUID serviceBayId) {}