package com.appointmentscheduler.scheduling.domain;

import java.util.Objects;
import java.util.UUID;

/** Technician and service bay assigned together for one appointment (FR-001). */
public record TechnicianBayPair(UUID technicianId, UUID serviceBayId) {

    public TechnicianBayPair {
        Objects.requireNonNull(technicianId, "technicianId");
        Objects.requireNonNull(serviceBayId, "serviceBayId");
    }
}