package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceBayRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.VehicleRepository;
import com.appointmentscheduler.scheduling.adapter.in.web.dto.AppointmentResponse;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.VehicleEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookAppointmentService {

    private final SchedulingPolicy schedulingPolicy;
    private final CustomerResolver customerResolver;
    private final ResourcePairResolver resourcePairResolver;
    private final VehicleRepository vehicleRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final TechnicianRepository technicianRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final AppointmentRepository appointmentRepository;
    private final IdempotencyService idempotencyService;
    private final Counter bookingConflicts;

    public BookAppointmentService(
            SchedulingPolicy schedulingPolicy,
            CustomerResolver customerResolver,
            ResourcePairResolver resourcePairResolver,
            VehicleRepository vehicleRepository,
            ServiceTypeRepository serviceTypeRepository,
            TechnicianRepository technicianRepository,
            ServiceBayRepository serviceBayRepository,
            AppointmentRepository appointmentRepository,
            IdempotencyService idempotencyService,
            MeterRegistry meterRegistry) {
        this.schedulingPolicy = schedulingPolicy;
        this.customerResolver = customerResolver;
        this.resourcePairResolver = resourcePairResolver;
        this.vehicleRepository = vehicleRepository;
        this.serviceTypeRepository = serviceTypeRepository;
        this.technicianRepository = technicianRepository;
        this.serviceBayRepository = serviceBayRepository;
        this.appointmentRepository = appointmentRepository;
        this.idempotencyService = idempotencyService;
        this.bookingConflicts = meterRegistry.counter("booking.conflicts");
    }

    @Transactional
    public AppointmentEntity book(BookAppointmentCommand command) {
        return book(command, null);
    }

    @Transactional
    public AppointmentEntity book(BookAppointmentCommand command, PendingIdempotencyRecord idempotencyRecord) {
        schedulingPolicy.requireResourcesTogetherOrNeither(command.technicianId(), command.serviceBayId());

        VehicleEntity vehicle =
                vehicleRepository
                        .findById(command.vehicleId())
                        .orElseThrow(() -> validationError("Unknown vehicleId"));
        if (!vehicle.getDealershipId().equals(command.dealershipId())) {
            throw validationError("Vehicle is not registered at the requested dealership");
        }

        ServiceTypeEntity serviceType =
                serviceTypeRepository
                        .findById(command.serviceTypeId())
                        .orElseThrow(() -> validationError("Unknown serviceTypeId"));
        if (!serviceType.getDealershipId().equals(command.dealershipId())) {
            throw validationError("Service type is not offered at the requested dealership");
        }

        UUID customerId = customerResolver.resolve(command.customerId(), vehicle.getCustomerId());

        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(command.startTime(), serviceType.getDurationMinutes());

        TechnicianBayPair pair =
                resourcePairResolver.resolve(
                        command.dealershipId(),
                        command.serviceTypeId(),
                        interval,
                        command.technicianId(),
                        command.serviceBayId());

        lockResourcesInAscendingOrder(pair.technicianId(), pair.serviceBayId());

        if (appointmentRepository.hasConfirmedTechnicianOverlap(
                        pair.technicianId(), interval.start(), interval.end(), null)
                || appointmentRepository.hasConfirmedServiceBayOverlap(
                        pair.serviceBayId(), interval.start(), interval.end(), null)) {
            bookingConflicts.increment();
            throw new SchedulingProblemException(
                    HttpStatus.CONFLICT, "BOOKING_CONFLICT", "The requested slot is no longer available");
        }

        AppointmentEntity saved =
                appointmentRepository.save(
                        AppointmentEntity.createConfirmed(
                                customerId,
                                vehicle.getId(),
                                command.dealershipId(),
                                command.serviceTypeId(),
                                pair.technicianId(),
                                pair.serviceBayId(),
                                interval.start(),
                                interval.end()));
        if (idempotencyRecord != null) {
            String responseJson =
                    idempotencyService.serializeResponse(AppointmentResponse.fromEntity(saved));
            idempotencyService.registerRecordAfterCommit(
                    idempotencyRecord.idempotencyKey(),
                    idempotencyRecord.requestFingerprint(),
                    saved,
                    responseJson);
        }
        return saved;
    }

    private void lockResourcesInAscendingOrder(UUID technicianId, UUID serviceBayId) {
        UUID first = technicianId.compareTo(serviceBayId) <= 0 ? technicianId : serviceBayId;
        if (first.equals(technicianId)) {
            technicianRepository
                    .findByIdForUpdate(technicianId)
                    .orElseThrow(() -> validationError("Unknown technicianId"));
            serviceBayRepository
                    .findByIdForUpdate(serviceBayId)
                    .orElseThrow(() -> validationError("Unknown serviceBayId"));
        } else {
            serviceBayRepository
                    .findByIdForUpdate(serviceBayId)
                    .orElseThrow(() -> validationError("Unknown serviceBayId"));
            technicianRepository
                    .findByIdForUpdate(technicianId)
                    .orElseThrow(() -> validationError("Unknown technicianId"));
        }
    }

    private static SchedulingProblemException validationError(String detail) {
        return new SchedulingProblemException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail);
    }
}