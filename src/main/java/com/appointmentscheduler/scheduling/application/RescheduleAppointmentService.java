package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceBayRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RescheduleAppointmentService {

    private static final Duration START_TIME_CLOCK_SKEW = Duration.ofMinutes(1);

    private final Clock clock;
    private final SchedulingPolicy schedulingPolicy;
    private final ResourcePairResolver resourcePairResolver;
    private final ServiceTypeRepository serviceTypeRepository;
    private final TechnicianRepository technicianRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentCallerPolicy appointmentCallerPolicy;
    private final DealershipSchedulingContextLoader schedulingContextLoader;
    private final Counter bookingConflicts;

    public RescheduleAppointmentService(
            Clock clock,
            SchedulingPolicy schedulingPolicy,
            ResourcePairResolver resourcePairResolver,
            ServiceTypeRepository serviceTypeRepository,
            TechnicianRepository technicianRepository,
            ServiceBayRepository serviceBayRepository,
            AppointmentRepository appointmentRepository,
            AppointmentCallerPolicy appointmentCallerPolicy,
            DealershipSchedulingContextLoader schedulingContextLoader,
            MeterRegistry meterRegistry) {
        this.clock = clock;
        this.schedulingPolicy = schedulingPolicy;
        this.resourcePairResolver = resourcePairResolver;
        this.serviceTypeRepository = serviceTypeRepository;
        this.technicianRepository = technicianRepository;
        this.serviceBayRepository = serviceBayRepository;
        this.appointmentRepository = appointmentRepository;
        this.appointmentCallerPolicy = appointmentCallerPolicy;
        this.schedulingContextLoader = schedulingContextLoader;
        this.bookingConflicts = meterRegistry.counter("booking.conflicts");
    }

    @Transactional
    public BookedAppointment reschedule(RescheduleAppointmentCommand command) {
        AppointmentEntity entity =
                appointmentRepository
                        .findByIdForUpdate(command.appointmentId())
                        .orElseThrow(() -> SchedulingProblemException.notFound("Appointment not found"));
        appointmentCallerPolicy.requireAccess(entity.getCustomerId());

        if (entity.getStatus() != AppointmentStatus.CONFIRMED) {
            throw SchedulingProblemException.appointmentNotConfirmable(
                    "Only CONFIRMED appointments can be rescheduled");
        }

        UUID technicianId = command.technicianId() != null ? command.technicianId() : entity.getTechnicianId();
        UUID serviceBayId = command.serviceBayId() != null ? command.serviceBayId() : entity.getServiceBayId();
        schedulingPolicy.requireResourcesTogetherOrNeither(command.technicianId(), command.serviceBayId());
        rejectStartTimeTooFarInPast(command.startTime());

        ServiceTypeEntity serviceType =
                serviceTypeRepository
                        .findById(entity.getServiceTypeId())
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown serviceTypeId"));

        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(command.startTime(), serviceType.getDurationMinutes());
        DealershipSchedulingContextLoader.DealershipSchedulingContext schedulingContext =
                schedulingContextLoader.load(entity.getDealershipId());
        if (!schedulingPolicy.isIntervalWithinShopHours(
                schedulingContext.zoneId(), schedulingContext.shopHours(), interval)) {
            throw SchedulingProblemException.validationError(
                    "The requested time is outside dealership opening hours");
        }

        TechnicianBayPair pair =
                resourcePairResolver.resolve(
                        entity.getDealershipId(),
                        entity.getServiceTypeId(),
                        interval,
                        technicianId,
                        serviceBayId);

        lockResourcesInAscendingOrder(pair.technicianId(), pair.serviceBayId());

        UUID excludeId = entity.getId();
        int turnoverMinutes = schedulingPolicy.turnoverMinutes();
        if (appointmentRepository.hasConfirmedTechnicianOverlap(
                        pair.technicianId(),
                        interval.start(),
                        interval.end(),
                        excludeId,
                        turnoverMinutes)
                || appointmentRepository.hasConfirmedServiceBayOverlap(
                        pair.serviceBayId(),
                        interval.start(),
                        interval.end(),
                        excludeId,
                        turnoverMinutes)) {
            bookingConflicts.increment();
            throw SchedulingProblemException.bookingConflict("The requested slot is no longer available");
        }

        entity.reschedule(interval.start(), interval.end(), pair.technicianId(), pair.serviceBayId());
        AppointmentEntity saved = appointmentRepository.save(entity);
        return BookedAppointment.fromEntity(saved);
    }

    private void lockResourcesInAscendingOrder(UUID technicianId, UUID serviceBayId) {
        UUID first = technicianId.compareTo(serviceBayId) <= 0 ? technicianId : serviceBayId;
        if (first.equals(technicianId)) {
            technicianRepository
                    .findByIdForUpdate(technicianId)
                    .orElseThrow(() -> SchedulingProblemException.validationError("Unknown technicianId"));
            serviceBayRepository
                    .findByIdForUpdate(serviceBayId)
                    .orElseThrow(() -> SchedulingProblemException.validationError("Unknown serviceBayId"));
        } else {
            serviceBayRepository
                    .findByIdForUpdate(serviceBayId)
                    .orElseThrow(() -> SchedulingProblemException.validationError("Unknown serviceBayId"));
            technicianRepository
                    .findByIdForUpdate(technicianId)
                    .orElseThrow(() -> SchedulingProblemException.validationError("Unknown technicianId"));
        }
    }

    private void rejectStartTimeTooFarInPast(Instant startTime) {
        Instant earliestAllowed = clock.instant().minus(START_TIME_CLOCK_SKEW);
        if (startTime.isBefore(earliestAllowed)) {
            throw SchedulingProblemException.validationError("startTime must not be in the past");
        }
    }
}