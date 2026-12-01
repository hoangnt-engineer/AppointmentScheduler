package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import java.time.Instant;
import java.util.UUID;

/** Confirmed booking snapshot for use-case results and idempotent replay (API shape without web DTOs). */
public record BookedAppointment(
        UUID id,
        UUID customerId,
        UUID vehicleId,
        UUID dealershipId,
        UUID serviceTypeId,
        UUID technicianId,
        UUID serviceBayId,
        Instant startTime,
        Instant endTime,
        AppointmentStatus status) {

    public static BookedAppointment fromEntity(AppointmentEntity entity) {
        return new BookedAppointment(
                entity.getId(),
                entity.getCustomerId(),
                entity.getVehicleId(),
                entity.getDealershipId(),
                entity.getServiceTypeId(),
                entity.getTechnicianId(),
                entity.getServiceBayId(),
                entity.getStartAt(),
                entity.getEndAt(),
                entity.getStatus());
    }
}