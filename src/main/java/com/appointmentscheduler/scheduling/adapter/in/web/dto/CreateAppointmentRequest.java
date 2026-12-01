package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record CreateAppointmentRequest(
        @NotNull UUID vehicleId,
        @NotNull UUID serviceTypeId,
        @NotNull UUID dealershipId,
        @NotNull Instant startTime,
        UUID customerId,
        UUID technicianId,
        UUID serviceBayId) {}