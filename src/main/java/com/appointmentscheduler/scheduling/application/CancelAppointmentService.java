package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelAppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentCallerPolicy appointmentCallerPolicy;
    private final IdempotencyService idempotencyService;

    public CancelAppointmentService(
            AppointmentRepository appointmentRepository,
            AppointmentCallerPolicy appointmentCallerPolicy,
            IdempotencyService idempotencyService) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentCallerPolicy = appointmentCallerPolicy;
        this.idempotencyService = idempotencyService;
    }

    @Transactional
    public BookedAppointment cancel(UUID appointmentId) {
        return cancelCommitted(appointmentId, null);
    }

    @Transactional
    public String cancelAsJson(UUID appointmentId, BookingIdempotencyContext idempotencyContext) {
        Optional<String> replay =
                idempotencyService.claimOrGetReplay(
                        idempotencyContext.idempotencyKey(), idempotencyContext.requestFingerprint());
        if (replay.isPresent()) {
            return replay.get();
        }
        BookedAppointment booked = cancelCommitted(appointmentId, idempotencyContext);
        return idempotencyService.serializeResponse(booked);
    }

    private BookedAppointment cancelCommitted(UUID appointmentId, BookingIdempotencyContext idempotencyContext) {
        AppointmentEntity entity =
                appointmentRepository
                        .findByIdForUpdate(appointmentId)
                        .orElseThrow(() -> SchedulingProblemException.notFound("Appointment not found"));
        appointmentCallerPolicy.requireAccess(entity.getCustomerId());

        if (entity.getStatus() == AppointmentStatus.CANCELLED) {
            BookedAppointment booked = BookedAppointment.fromEntity(entity);
            persistIdempotencyIfPresent(idempotencyContext, appointmentId, booked);
            return booked;
        }

        entity.markCancelled();
        AppointmentEntity saved = appointmentRepository.save(entity);
        BookedAppointment booked = BookedAppointment.fromEntity(saved);
        persistIdempotencyIfPresent(idempotencyContext, appointmentId, booked);
        return booked;
    }

    private void persistIdempotencyIfPresent(
            BookingIdempotencyContext idempotencyContext, UUID appointmentId, BookedAppointment booked) {
        if (idempotencyContext == null) {
            return;
        }
        idempotencyService.persistSuccessRecord(
                idempotencyContext.idempotencyKey(),
                idempotencyContext.requestFingerprint(),
                appointmentId,
                idempotencyService.serializeResponse(booked));
    }
}