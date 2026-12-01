package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.domain.EligibilityRules;
import com.appointmentscheduler.scheduling.domain.IntervalOverlap;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Shared book and availability rules (FR-010a). Command and query paths must use this class only.
 */
@Service
public class SchedulingPolicy {

    public static final Comparator<TechnicianBayPair> LOWEST_PAIR_ORDER =
            Comparator.comparing(TechnicianBayPair::technicianId)
                    .thenComparing(TechnicianBayPair::serviceBayId);

    public void requireResourcesTogetherOrNeither(UUID technicianId, UUID serviceBayId) {
        boolean hasTechnician = technicianId != null;
        boolean hasBay = serviceBayId != null;
        if (hasTechnician != hasBay) {
            throw SchedulingProblemException.validationError(
                    "technicianId and serviceBayId must be provided together or not at all");
        }
    }

    public boolean intervalsOverlap(ServiceInterval left, ServiceInterval right) {
        return IntervalOverlap.overlaps(left, right);
    }

    public boolean isPairEligible(
            UUID dealershipId,
            UUID serviceTypeId,
            UUID technicianDealershipId,
            Set<UUID> technicianSkillIds,
            Collection<UUID> requiredSkillIds,
            UUID bayDealershipId,
            Set<UUID> baySupportedServiceTypeIds) {
        Objects.requireNonNull(dealershipId, "dealershipId");
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        return EligibilityRules.pairEligible(
                dealershipId,
                serviceTypeId,
                technicianDealershipId,
                technicianSkillIds,
                requiredSkillIds,
                bayDealershipId,
                baySupportedServiceTypeIds);
    }

    public Optional<TechnicianBayPair> selectLowestEligiblePair(List<TechnicianBayPair> eligiblePairs) {
        return eligiblePairs.stream().min(LOWEST_PAIR_ORDER);
    }
}