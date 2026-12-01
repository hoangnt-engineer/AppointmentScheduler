package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListAppointmentsService {

    private final AppointmentRepository appointmentRepository;

    public ListAppointmentsService(AppointmentRepository appointmentRepository) {
        this.appointmentRepository = appointmentRepository;
    }

    @Transactional(readOnly = true)
    public List<BookedAppointment> listForCustomer(UUID customerId, AppointmentStatus statusFilter) {
        List<BookedAppointment> appointments;
        if (statusFilter == null) {
            appointments = appointmentRepository.findByCustomerIdOrderByStartAtAsc(customerId).stream()
                    .map(BookedAppointment::fromEntity)
                    .toList();
        } else {
            appointments =
                    appointmentRepository
                            .findByCustomerIdAndStatusOrderByStartAtAsc(customerId, statusFilter)
                            .stream()
                            .map(BookedAppointment::fromEntity)
                            .toList();
        }
        return appointments;
    }
}