package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record RescheduleAppointmentRequest(
        @NotNull Instant startTime, UUID technicianId, UUID serviceBayId) {}