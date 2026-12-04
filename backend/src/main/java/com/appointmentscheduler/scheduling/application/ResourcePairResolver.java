package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.AppointmentRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.BayServiceTypeRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceBayRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ServiceTypeSkillRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.TechnicianSkillRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.ConfirmedAppointmentIntervalView;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceBayEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeSkillEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianSkillEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Resolves an explicit or auto-assigned technician–bay pair using {@link SchedulingPolicy} (FR-001, FR-010a).
 */
@Service
public class ResourcePairResolver {

    private final SchedulingPolicy schedulingPolicy;
    private final TechnicianRepository technicianRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final TechnicianSkillRepository technicianSkillRepository;
    private final ServiceTypeSkillRepository serviceTypeSkillRepository;
    private final BayServiceTypeRepository bayServiceTypeRepository;
    private final AppointmentRepository appointmentRepository;
    private final DealershipSchedulingContextLoader schedulingContextLoader;
    private final AutoAssignPairSelector autoAssignPairSelector;

    public ResourcePairResolver(
            SchedulingPolicy schedulingPolicy,
            TechnicianRepository technicianRepository,
            ServiceBayRepository serviceBayRepository,
            TechnicianSkillRepository technicianSkillRepository,
            ServiceTypeSkillRepository serviceTypeSkillRepository,
            BayServiceTypeRepository bayServiceTypeRepository,
            AppointmentRepository appointmentRepository,
            DealershipSchedulingContextLoader schedulingContextLoader,
            AutoAssignPairSelector autoAssignPairSelector) {
        this.schedulingPolicy = schedulingPolicy;
        this.technicianRepository = technicianRepository;
        this.serviceBayRepository = serviceBayRepository;
        this.technicianSkillRepository = technicianSkillRepository;
        this.serviceTypeSkillRepository = serviceTypeSkillRepository;
        this.bayServiceTypeRepository = bayServiceTypeRepository;
        this.appointmentRepository = appointmentRepository;
        this.schedulingContextLoader = schedulingContextLoader;
        this.autoAssignPairSelector = Objects.requireNonNull(autoAssignPairSelector);
    }

    public TechnicianBayPair resolve(
            UUID dealershipId,
            UUID serviceTypeId,
            ServiceInterval interval,
            UUID technicianId,
            UUID serviceBayId) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        Objects.requireNonNull(interval, "interval");

        boolean autoAssign = technicianId == null && serviceBayId == null;
        if (!autoAssign) {
            Objects.requireNonNull(technicianId, "technicianId");
            Objects.requireNonNull(serviceBayId, "serviceBayId");
            return resolveExplicit(dealershipId, serviceTypeId, technicianId, serviceBayId);
        }
        return loadAutoAssignCatalog(dealershipId, serviceTypeId, interval.start(), interval.end())
                .resolveFreePairForBooking(interval);
    }

    /** Preloads dealership resources and confirmed bookings for {@code [windowStart, windowEnd)}. */
    public AutoAssignCatalog loadAutoAssignCatalog(
            UUID dealershipId, UUID serviceTypeId, Instant windowStart, Instant windowEnd) {
        List<TechnicianEntity> technicians = technicianRepository.findByDealershipIdOrderByIdAsc(dealershipId);
        List<ServiceBayEntity> bays = serviceBayRepository.findByDealershipIdOrderByIdAsc(dealershipId);
        Set<UUID> dealershipBayIds =
                bays.stream().map(ServiceBayEntity::getId).collect(Collectors.toUnmodifiableSet());
        Set<UUID> bayIdsSupportingServiceType =
                bayServiceTypeRepository.findByServiceTypeId(serviceTypeId).stream()
                        .map(link -> link.getServiceBayId())
                        .filter(dealershipBayIds::contains)
                        .collect(Collectors.toUnmodifiableSet());

        List<UUID> technicianIds = technicians.stream().map(TechnicianEntity::getId).toList();
        Map<UUID, Set<UUID>> skillIdsByTechnicianId = new HashMap<>();
        if (!technicianIds.isEmpty()) {
            for (TechnicianSkillEntity link : technicianSkillRepository.findByTechnicianIdIn(technicianIds)) {
                skillIdsByTechnicianId
                        .computeIfAbsent(link.getTechnicianId(), ignored -> new HashSet<>())
                        .add(link.getSkillId());
            }
        }
        for (TechnicianEntity technician : technicians) {
            skillIdsByTechnicianId.putIfAbsent(technician.getId(), Set.of());
        }

        Set<UUID> technicianIdSet = technicians.stream().map(TechnicianEntity::getId).collect(Collectors.toSet());
        Set<UUID> serviceBayIdSet = bays.stream().map(ServiceBayEntity::getId).collect(Collectors.toSet());
        ConfirmedResourceSchedule confirmedBookings =
                buildConfirmedSchedule(dealershipId, windowStart, windowEnd, technicianIdSet, serviceBayIdSet);
        DealershipSchedulingContextLoader.DealershipSchedulingContext schedulingContext =
                schedulingContextLoader.load(dealershipId);

        return new AutoAssignCatalog(
                dealershipId,
                serviceTypeId,
                loadRequiredSkillIds(serviceTypeId),
                technicians,
                bays,
                bayIdsSupportingServiceType,
                skillIdsByTechnicianId,
                schedulingContext.zoneId(),
                schedulingContext.shopHours(),
                schedulingPolicy,
                confirmedBookings,
                autoAssignPairSelector);
    }

    private ConfirmedResourceSchedule buildConfirmedSchedule(
            UUID dealershipId,
            Instant windowStart,
            Instant windowEnd,
            Set<UUID> technicianIds,
            Set<UUID> serviceBayIds) {
        if (technicianIds.isEmpty() && serviceBayIds.isEmpty()) {
            return ConfirmedResourceSchedule.empty(schedulingPolicy);
        }
        Instant overlapProbeStart = schedulingPolicy.overlapProbeStart(windowStart);
        List<ConfirmedAppointmentIntervalView> rows =
                appointmentRepository.findConfirmedIntervalsByDealershipOverlapping(
                        dealershipId, overlapProbeStart, windowEnd);
        List<ConfirmedResourceSchedule.ConfirmedBookingInterval> intervals = new ArrayList<>(rows.size());
        for (ConfirmedAppointmentIntervalView row : rows) {
            intervals.add(
                    new ConfirmedResourceSchedule.ConfirmedBookingInterval(
                            row.getTechnicianId(),
                            row.getServiceBayId(),
                            new ServiceInterval(row.getStartAt(), row.getEndAt())));
        }
        return ConfirmedResourceSchedule.index(intervals, schedulingPolicy);
    }

    private TechnicianBayPair resolveExplicit(
            UUID dealershipId, UUID serviceTypeId, UUID technicianId, UUID serviceBayId) {
        TechnicianEntity technician =
                technicianRepository
                        .findById(technicianId)
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown technicianId"));
        ServiceBayEntity bay =
                serviceBayRepository
                        .findById(serviceBayId)
                        .orElseThrow(() -> SchedulingProblemException.validationError("Unknown serviceBayId"));

        if (!technician.getDealershipId().equals(dealershipId) || !bay.getDealershipId().equals(dealershipId)) {
            throw SchedulingProblemException.validationError(
                    "Technician or bay is not at the requested dealership");
        }

        if (!bayServiceTypeRepository.existsByServiceBayIdAndServiceTypeId(serviceBayId, serviceTypeId)) {
            throw SchedulingProblemException.validationError("Service bay does not support the service type");
        }

        Set<UUID> requiredSkills = loadRequiredSkillIds(serviceTypeId);
        Set<UUID> technicianSkills = loadTechnicianSkillIds(technicianId);
        boolean eligible =
                schedulingPolicy.isPairEligible(
                        dealershipId,
                        serviceTypeId,
                        technician.getDealershipId(),
                        technicianSkills,
                        requiredSkills,
                        bay.getDealershipId(),
                        Set.of(serviceTypeId));

        if (!eligible) {
            throw SchedulingProblemException.validationError(
                    "Technician and bay pair is not eligible for this service type");
        }

        return new TechnicianBayPair(technicianId, serviceBayId);
    }

    private Set<UUID> loadRequiredSkillIds(UUID serviceTypeId) {
        Set<UUID> ids = new HashSet<>();
        for (ServiceTypeSkillEntity link : serviceTypeSkillRepository.findByServiceTypeId(serviceTypeId)) {
            ids.add(link.getSkillId());
        }
        return ids;
    }

    private Set<UUID> loadTechnicianSkillIds(UUID technicianId) {
        Set<UUID> ids = new HashSet<>();
        for (TechnicianSkillEntity link : technicianSkillRepository.findByTechnicianId(technicianId)) {
            ids.add(link.getSkillId());
        }
        return ids;
    }

}