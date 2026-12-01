package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceBayEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianEntity;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.ShopHours;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Preloaded dealership resources for auto-assign (one catalog per availability range request).
 */
public final class AutoAssignCatalog {

    private final UUID dealershipId;
    private final UUID serviceTypeId;
    private final Set<UUID> requiredSkillIds;
    private final List<TechnicianEntity> technicians;
    private final List<ServiceBayEntity> bays;
    private final Set<UUID> bayIdsSupportingServiceType;
    private final Map<UUID, Set<UUID>> skillIdsByTechnicianId;
    private final Set<UUID> baySupportedServiceTypeIds;
    private final ZoneId dealershipZoneId;
    private final ShopHours shopHours;
    private final SchedulingPolicy schedulingPolicy;
    private final ConfirmedResourceSchedule confirmedBookings;

    AutoAssignCatalog(
            UUID dealershipId,
            UUID serviceTypeId,
            Set<UUID> requiredSkillIds,
            List<TechnicianEntity> technicians,
            List<ServiceBayEntity> bays,
            Set<UUID> bayIdsSupportingServiceType,
            Map<UUID, Set<UUID>> skillIdsByTechnicianId,
            ZoneId dealershipZoneId,
            ShopHours shopHours,
            SchedulingPolicy schedulingPolicy,
            ConfirmedResourceSchedule confirmedBookings) {
        this.dealershipId = Objects.requireNonNull(dealershipId);
        this.serviceTypeId = Objects.requireNonNull(serviceTypeId);
        this.requiredSkillIds = Set.copyOf(requiredSkillIds);
        this.technicians = List.copyOf(technicians);
        this.bays = List.copyOf(bays);
        this.bayIdsSupportingServiceType = Set.copyOf(bayIdsSupportingServiceType);
        this.skillIdsByTechnicianId = Map.copyOf(skillIdsByTechnicianId);
        this.baySupportedServiceTypeIds = Set.of(serviceTypeId);
        this.dealershipZoneId = Objects.requireNonNull(dealershipZoneId, "dealershipZoneId");
        this.shopHours = Objects.requireNonNull(shopHours, "shopHours");
        this.schedulingPolicy = schedulingPolicy;
        this.confirmedBookings = Objects.requireNonNull(confirmedBookings);
    }

    public Optional<TechnicianBayPair> findLowestFreePair(ServiceInterval interval) {
        if (!schedulingPolicy.isIntervalWithinShopHours(dealershipZoneId, shopHours, interval)) {
            return Optional.empty();
        }

        Instant startAt = interval.start();
        Instant endAt = interval.end();

        TechnicianBayPair lowestFreePair = null;
        for (TechnicianEntity technician : technicians) {
            Set<UUID> technicianSkills =
                    skillIdsByTechnicianId.getOrDefault(technician.getId(), Set.of());
            for (ServiceBayEntity bay : bays) {
                if (!bayIdsSupportingServiceType.contains(bay.getId())) {
                    continue;
                }
                boolean eligible =
                        schedulingPolicy.isPairEligible(
                                dealershipId,
                                serviceTypeId,
                                technician.getDealershipId(),
                                technicianSkills,
                                requiredSkillIds,
                                bay.getDealershipId(),
                                baySupportedServiceTypeIds);
                if (!eligible) {
                    continue;
                }
                if (confirmedBookings.technicianOccupied(technician.getId(), startAt, endAt)
                        || confirmedBookings.serviceBayOccupied(bay.getId(), startAt, endAt)) {
                    continue;
                }
                TechnicianBayPair candidate = new TechnicianBayPair(technician.getId(), bay.getId());
                if (lowestFreePair == null
                        || SchedulingPolicy.LOWEST_PAIR_ORDER.compare(candidate, lowestFreePair) < 0) {
                    lowestFreePair = candidate;
                }
            }
        }

        return Optional.ofNullable(lowestFreePair);
    }

    public TechnicianBayPair resolveLowestFreePair(ServiceInterval interval) {
        return findLowestFreePair(interval)
                .orElseThrow(
                        () -> SchedulingProblemException.resourceUnavailable(
                                "No technician and bay are available for the requested time"));
    }
}