package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import java.time.Instant;
import java.util.UUID;

public record AppointmentResponse(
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

    public static AppointmentResponse fromEntity(AppointmentEntity entity) {
        return new AppointmentResponse(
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