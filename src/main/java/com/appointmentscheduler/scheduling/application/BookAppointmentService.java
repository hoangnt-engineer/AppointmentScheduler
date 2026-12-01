package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceBayRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.VehicleRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.VehicleEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookAppointmentService {

    private static final Duration START_TIME_CLOCK_SKEW = Duration.ofMinutes(1);

    private final Clock clock;
    private final SchedulingPolicy schedulingPolicy;
    private final CustomerResolver customerResolver;
    private final ResourcePairResolver resourcePairResolver;
    private final VehicleRepository vehicleRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final TechnicianRepository technicianRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final AppointmentRepository appointmentRepository;
    private final IdempotencyService idempotencyService;
    private final DealershipSchedulingContextLoader schedulingContextLoader;
    private final Counter bookingConflicts;

    public BookAppointmentService(
            Clock clock,
            SchedulingPolicy schedulingPolicy,
            CustomerResolver customerResolver,
            ResourcePairResolver resourcePairResolver,
            VehicleRepository vehicleRepository,
            ServiceTypeRepository serviceTypeRepository,
            TechnicianRepository technicianRepository,
            ServiceBayRepository serviceBayRepository,
            AppointmentRepository appointmentRepository,
            IdempotencyService idempotencyService,
            DealershipSchedulingContextLoader schedulingContextLoader,
            MeterRegistry meterRegistry) {
        this.clock = clock;
        this.schedulingPolicy = schedulingPolicy;
        this.customerResolver = customerResolver;
        this.resourcePairResolver = resourcePairResolver;
        this.vehicleRepository = vehicleRepository;
        this.serviceTypeRepository = serviceTypeRepository;
        this.technicianRepository = technicianRepository;
        this.serviceBayRepository = serviceBayRepository;
        this.appointmentRepository = appointmentRepository;
        this.idempotencyService = idempotencyService;
        this.schedulingContextLoader = schedulingContextLoader;
        this.bookingConflicts = meterRegistry.counter("booking.conflicts");
    }

    @Transactional
    public BookAppointmentResult book(BookAppointmentCommand command) {
        return book(command, null);
    }

    @Transactional
    public BookAppointmentResult book(BookAppointmentCommand command, BookingIdempotencyContext idempotencyContext) {
        if (idempotencyContext != null) {
            Optional<String> replay =
                    idempotencyService.claimOrGetReplay(
                            idempotencyContext.idempotencyKey(), idempotencyContext.requestFingerprint());
            if (replay.isPresent()) {
                return BookAppointmentResult.replay(replay.get());
            }
        }

        schedulingPolicy.requireResourcesTogetherOrNeither(command.technicianId(), command.serviceBayId());
        rejectStartTimeTooFarInPast(command.startTime());

        VehicleEntity vehicle =
                vehicleRepository
                        .findById(command.vehicleId())
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown vehicleId"));
        if (!vehicle.getDealershipId().equals(command.dealershipId())) {
            throw SchedulingProblemException.validationError(
                    "Vehicle is not registered at the requested dealership");
        }

        ServiceTypeEntity serviceType =
                serviceTypeRepository
                        .findById(command.serviceTypeId())
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown serviceTypeId"));
        if (!serviceType.getDealershipId().equals(command.dealershipId())) {
            throw SchedulingProblemException.validationError(
                    "Service type is not offered at the requested dealership");
        }

        UUID customerId = customerResolver.resolve(command.customerId(), vehicle.getCustomerId());

        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(command.startTime(), serviceType.getDurationMinutes());
        DealershipSchedulingContextLoader.DealershipSchedulingContext schedulingContext =
                schedulingContextLoader.load(command.dealershipId());
        if (!schedulingPolicy.isIntervalWithinShopHours(
                schedulingContext.zoneId(), schedulingContext.shopHours(), interval)) {
            throw SchedulingProblemException.validationError(
                    "The requested time is outside dealership opening hours");
        }

        TechnicianBayPair pair =
                resourcePairResolver.resolve(
                        command.dealershipId(),
                        command.serviceTypeId(),
                        interval,
                        command.technicianId(),
                        command.serviceBayId());

        lockResourcesInAscendingOrder(pair.technicianId(), pair.serviceBayId());

        int turnoverMinutes = schedulingPolicy.turnoverMinutes();
        if (appointmentRepository.hasConfirmedTechnicianOverlap(
                        pair.technicianId(),
                        interval.start(),
                        interval.end(),
                        null,
                        turnoverMinutes)
                || appointmentRepository.hasConfirmedServiceBayOverlap(
                        pair.serviceBayId(),
                        interval.start(),
                        interval.end(),
                        null,
                        turnoverMinutes)) {
            bookingConflicts.increment();
            throw SchedulingProblemException.bookingConflict("The requested slot is no longer available");
        }

        Instant bookedAt = clock.instant();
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
                                interval.end(),
                                bookedAt));
        BookedAppointment booked = BookedAppointment.fromEntity(saved);
        String responseJson = idempotencyService.serializeResponse(booked);
        if (idempotencyContext != null) {
            idempotencyService.persistSuccessRecord(
                    idempotencyContext.idempotencyKey(),
                    idempotencyContext.requestFingerprint(),
                    booked.id(),
                    responseJson);
        }
        return BookAppointmentResult.created(booked, responseJson);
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