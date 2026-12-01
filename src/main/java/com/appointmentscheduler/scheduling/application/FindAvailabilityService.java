package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.SlotGrid;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Query-side availability (FR-010). Eligibility and overlap rules come from {@link SchedulingPolicy} via {@link ResourcePairResolver}. */
@Service
public class FindAvailabilityService {

    private static final int MAX_RANGE_DAYS = 31;

    private final ResourcePairResolver resourcePairResolver;
    private final ServiceTypeRepository serviceTypeRepository;

    public FindAvailabilityService(
            ResourcePairResolver resourcePairResolver, ServiceTypeRepository serviceTypeRepository) {
        this.resourcePairResolver = resourcePairResolver;
        this.serviceTypeRepository = serviceTypeRepository;
    }

    @Transactional(readOnly = true)
    public List<BookableSlot> listBookableSlots(
            UUID dealershipId, UUID serviceTypeId, Instant from, Instant to) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");

        validateRangeWindow(from, to);
        ServiceTypeEntity serviceType = loadServiceType(dealershipId, serviceTypeId);
        int durationMinutes = serviceType.getDurationMinutes();

        List<BookableSlot> slots = new ArrayList<>();
        for (Instant start : SlotGrid.slotStarts(from, to, durationMinutes)) {
            ServiceInterval interval = ServiceInterval.fromStartAndDurationMinutes(start, durationMinutes);
            resolveAutoPair(dealershipId, serviceTypeId, interval)
                    .ifPresent(pair -> slots.add(new BookableSlot(interval, pair)));
        }
        return slots;
    }

    @Transactional(readOnly = true)
    public AvailabilityCheckOutcome checkSlot(UUID dealershipId, UUID serviceTypeId, Instant startTime) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        Objects.requireNonNull(startTime, "startTime");

        ServiceTypeEntity serviceType = loadServiceType(dealershipId, serviceTypeId);
        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(startTime, serviceType.getDurationMinutes());
        return resolveAutoPair(dealershipId, serviceTypeId, interval)
                .map(pair -> AvailabilityCheckOutcome.bookable(interval, pair))
                .orElseGet(AvailabilityCheckOutcome::notBookable);
    }

    private void validateRangeWindow(Instant from, Instant to) {
        if (!from.isBefore(to)) {
            throw new SchedulingProblemException(
                    HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "from must be before to");
        }
        if (to.isAfter(from.plus(MAX_RANGE_DAYS, ChronoUnit.DAYS))) {
            throw new SchedulingProblemException(
                    HttpStatus.BAD_REQUEST,
                    "RANGE_TOO_WIDE",
                    "Availability range must not exceed " + MAX_RANGE_DAYS + " days");
        }
    }

    private ServiceTypeEntity loadServiceType(UUID dealershipId, UUID serviceTypeId) {
        ServiceTypeEntity serviceType =
                serviceTypeRepository
                        .findById(serviceTypeId)
                        .orElseThrow(
                                () -> new SchedulingProblemException(
                                        HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Unknown serviceTypeId"));
        if (!serviceType.getDealershipId().equals(dealershipId)) {
            throw new SchedulingProblemException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "Service type is not offered at the requested dealership");
        }
        return serviceType;
    }

    private Optional<TechnicianBayPair> resolveAutoPair(
            UUID dealershipId, UUID serviceTypeId, ServiceInterval interval) {
        try {
            return Optional.of(
                    resourcePairResolver.resolve(dealershipId, serviceTypeId, interval, null, null));
        } catch (SchedulingProblemException ex) {
            if (ex.getStatus() == HttpStatus.CONFLICT) {
                return Optional.empty();
            }
            throw ex;
        }
    }

    public record BookableSlot(ServiceInterval interval, TechnicianBayPair pair) {}

    public record AvailabilityCheckOutcome(
            boolean bookable,
            Instant startTime,
            Instant endTime,
            UUID technicianId,
            UUID serviceBayId) {

        static AvailabilityCheckOutcome bookable(ServiceInterval interval, TechnicianBayPair pair) {
            return new AvailabilityCheckOutcome(
                    true, interval.start(), interval.end(), pair.technicianId(), pair.serviceBayId());
        }

        static AvailabilityCheckOutcome notBookable() {
            return new AvailabilityCheckOutcome(false, null, null, null, null);
        }
    }
}