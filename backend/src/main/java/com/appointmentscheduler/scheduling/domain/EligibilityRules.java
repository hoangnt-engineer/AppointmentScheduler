package com.appointmentscheduler.scheduling.domain;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Pure skill, dealership, and bay-support checks (FR-003, system-design §4.2). */
public final class EligibilityRules {

    private EligibilityRules() {}

    public static boolean hasAllSkills(Set<UUID> technicianSkillIds, Collection<UUID> requiredSkillIds) {
        if (requiredSkillIds.isEmpty()) {
            return true;
        }
        return technicianSkillIds.containsAll(requiredSkillIds);
    }

    public static boolean sameDealership(UUID resourceDealershipId, UUID requestedDealershipId) {
        return resourceDealershipId.equals(requestedDealershipId);
    }

    public static boolean baySupportsServiceType(Set<UUID> supportedServiceTypeIds, UUID serviceTypeId) {
        return supportedServiceTypeIds.contains(serviceTypeId);
    }

    public static boolean technicianEligible(
            UUID technicianDealershipId,
            UUID requestedDealershipId,
            Set<UUID> technicianSkillIds,
            Collection<UUID> requiredSkillIds) {
        return sameDealership(technicianDealershipId, requestedDealershipId)
                && hasAllSkills(technicianSkillIds, requiredSkillIds);
    }

    public static boolean bayEligible(
            UUID bayDealershipId,
            UUID requestedDealershipId,
            Set<UUID> supportedServiceTypeIds,
            UUID serviceTypeId) {
        return sameDealership(bayDealershipId, requestedDealershipId)
                && baySupportsServiceType(supportedServiceTypeIds, serviceTypeId);
    }

    public static boolean pairEligible(
            UUID requestedDealershipId,
            UUID serviceTypeId,
            UUID technicianDealershipId,
            Set<UUID> technicianSkillIds,
            Collection<UUID> requiredSkillIds,
            UUID bayDealershipId,
            Set<UUID> baySupportedServiceTypeIds) {
        Objects.requireNonNull(serviceTypeId, "serviceTypeId");
        return technicianEligible(
                        technicianDealershipId, requestedDealershipId, technicianSkillIds, requiredSkillIds)
                && bayEligible(bayDealershipId, requestedDealershipId, baySupportedServiceTypeIds, serviceTypeId);
    }
}