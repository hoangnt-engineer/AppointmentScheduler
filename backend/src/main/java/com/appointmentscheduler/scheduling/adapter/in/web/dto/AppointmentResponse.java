package com.appointmentscheduler.scheduling.adapter.in.web.dto;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import com.appointmentscheduler.scheduling.application.BookedAppointment;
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
        return from(BookedAppointment.fromEntity(entity));
    }

    public static AppointmentResponse from(BookedAppointment booked) {
        return new AppointmentResponse(
                booked.id(),
                booked.customerId(),
                booked.vehicleId(),
                booked.dealershipId(),
                booked.serviceTypeId(),
                booked.technicianId(),
                booked.serviceBayId(),
                booked.startTime(),
                booked.endTime(),
                booked.status());
    }
}