package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import java.util.List;

public record AvailabilityRangeResponse(List<AvailabilitySlot> slots) {}