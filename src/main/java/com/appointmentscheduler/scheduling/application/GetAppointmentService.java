package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetAppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentCallerPolicy appointmentCallerPolicy;

    public GetAppointmentService(
            AppointmentRepository appointmentRepository, AppointmentCallerPolicy appointmentCallerPolicy) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentCallerPolicy = appointmentCallerPolicy;
    }

    @Transactional(readOnly = true)
    public BookedAppointment get(UUID appointmentId) {
        AppointmentEntity entity =
                appointmentRepository
                        .findById(appointmentId)
                        .orElseThrow(() -> SchedulingProblemException.notFound("Appointment not found"));
        appointmentCallerPolicy.requireAccess(entity.getCustomerId());
        return BookedAppointment.fromEntity(entity);
    }
}