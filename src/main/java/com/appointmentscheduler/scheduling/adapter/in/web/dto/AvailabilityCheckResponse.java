package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import java.time.Instant;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AvailabilityCheckResponse(
        boolean bookable, Instant startTime, Instant endTime, UUID technicianId, UUID serviceBayId) {}