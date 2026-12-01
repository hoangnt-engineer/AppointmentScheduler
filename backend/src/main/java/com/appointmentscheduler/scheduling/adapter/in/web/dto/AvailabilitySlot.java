package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import java.time.Instant;
import java.util.UUID;

public record AvailabilitySlot(Instant startTime, Instant endTime, UUID technicianId, UUID serviceBayId) {}