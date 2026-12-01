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
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Query-side availability (FR-010). Eligibility and overlap rules come from {@link SchedulingPolicy} via
 * {@link ResourcePairResolver}. Each request uses one confirmed-booking snapshot for the range; slots booked during
 * the request appear on a subsequent call.
 */
@Service
public class FindAvailabilityService {

    private static final int MAX_RANGE_DAYS = 31;

    private final ResourcePairResolver resourcePairResolver;
    private final ServiceTypeRepository serviceTypeRepository;
    private final SchedulingPolicy schedulingPolicy;
    private final DealershipSchedulingContextLoader schedulingContextLoader;

    public FindAvailabilityService(
            ResourcePairResolver resourcePairResolver,
            ServiceTypeRepository serviceTypeRepository,
            SchedulingPolicy schedulingPolicy,
            DealershipSchedulingContextLoader schedulingContextLoader) {
        this.resourcePairResolver = resourcePairResolver;
        this.serviceTypeRepository = serviceTypeRepository;
        this.schedulingPolicy = schedulingPolicy;
        this.schedulingContextLoader = schedulingContextLoader;
    }

    @Transactional(readOnly = true)
    public List<BookableSlot> listBookableSlots(
            UUID dealershipId, UUID serviceTypeId, Instant rangeStart, Instant rangeEnd) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        Objects.requireNonNull(rangeStart, "rangeStart");
        Objects.requireNonNull(rangeEnd, "rangeEnd");

        validateRangeWindow(rangeStart, rangeEnd);
        ServiceTypeEntity serviceType = loadServiceType(dealershipId, serviceTypeId);
        int durationMinutes = serviceType.getDurationMinutes();

        DealershipSchedulingContextLoader.DealershipSchedulingContext schedulingContext =
                schedulingContextLoader.load(dealershipId);
        AutoAssignCatalog catalog =
                resourcePairResolver.loadAutoAssignCatalog(dealershipId, serviceTypeId, rangeStart, rangeEnd);
        List<BookableSlot> bookableSlots = new ArrayList<>();
        for (Instant slotStart :
                SlotGrid.slotStarts(
                        rangeStart, rangeEnd, durationMinutes, schedulingContext.zoneId())) {
            if (!schedulingPolicy.isStartTimeBookable(slotStart)) {
                continue;
            }
            ServiceInterval interval = ServiceInterval.fromStartAndDurationMinutes(slotStart, durationMinutes);
            catalog.findLowestFreePair(interval)
                    .ifPresent(resourcePair -> bookableSlots.add(new BookableSlot(interval, resourcePair)));
        }
        return bookableSlots;
    }

    @Transactional(readOnly = true)
    public AvailabilityCheckResult checkSlot(UUID dealershipId, UUID serviceTypeId, Instant startTime) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        Objects.requireNonNull(startTime, "startTime");

        if (!schedulingPolicy.isStartTimeBookable(startTime)) {
            return AvailabilityCheckResult.notBookable();
        }

        ServiceTypeEntity serviceType = loadServiceType(dealershipId, serviceTypeId);
        ServiceInterval interval =
                ServiceInterval.fromStartAndDurationMinutes(startTime, serviceType.getDurationMinutes());
        return resourcePairResolver
                .loadAutoAssignCatalog(dealershipId, serviceTypeId, startTime, interval.end())
                .findLowestFreePair(interval)
                .map(resourcePair -> AvailabilityCheckResult.bookable(interval, resourcePair))
                .orElseGet(AvailabilityCheckResult::notBookable);
    }

    private void validateRangeWindow(Instant rangeStart, Instant rangeEnd) {
        if (!rangeStart.isBefore(rangeEnd)) {
            throw SchedulingProblemException.validationError("from must be before to");
        }
        if (rangeEnd.isAfter(rangeStart.plus(MAX_RANGE_DAYS, ChronoUnit.DAYS))) {
            throw SchedulingProblemException.rangeTooWide(
                    "Availability range must not exceed " + MAX_RANGE_DAYS + " days");
        }
    }

    private ServiceTypeEntity loadServiceType(UUID dealershipId, UUID serviceTypeId) {
        ServiceTypeEntity serviceType =
                serviceTypeRepository
                        .findById(serviceTypeId)
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown serviceTypeId"));
        if (!serviceType.getDealershipId().equals(dealershipId)) {
            throw SchedulingProblemException.validationError(
                    "Service type is not offered at the requested dealership");
        }
        return serviceType;
    }

}