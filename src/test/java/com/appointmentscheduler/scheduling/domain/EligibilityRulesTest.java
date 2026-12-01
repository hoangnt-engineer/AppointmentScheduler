package com.appointmentscheduler.scheduling.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** SK-01: technician–service_type skill matrix via {@link EligibilityRules#hasAllSkills} (no Spring). */
class EligibilityRulesTest {

    private static final UUID DEALERSHIP_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID DEALERSHIP_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID SERVICE_TYPE = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID SKILL_OIL = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SKILL_DIESEL = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Test
    void hasAllSkills_emptyRequired_isAlwaysEligible() {
        assertTrue(EligibilityRules.hasAllSkills(Set.of(SKILL_OIL), List.of()));
        assertTrue(EligibilityRules.hasAllSkills(Set.of(), List.of()));
    }

    @Test
    void hasAllSkills_holdsEveryRequiredSkill_returnsTrue() {
        Set<UUID> techSkills = Set.of(SKILL_OIL, SKILL_DIESEL);
        List<UUID> required = List.of(SKILL_OIL, SKILL_DIESEL);

        assertTrue(EligibilityRules.hasAllSkills(techSkills, required));
    }

    @Test
    void hasAllSkills_missingOneRequiredSkill_returnsFalse() {
        Set<UUID> techSkills = Set.of(SKILL_OIL);
        List<UUID> required = List.of(SKILL_OIL, SKILL_DIESEL);

        assertFalse(EligibilityRules.hasAllSkills(techSkills, required));
    }

    @Test
    void hasAllSkills_extraSkillsStillQualifies() {
        Set<UUID> techSkills = Set.of(SKILL_OIL, SKILL_DIESEL);
        List<UUID> required = List.of(SKILL_OIL);

        assertTrue(EligibilityRules.hasAllSkills(techSkills, required));
    }

    @Test
    void technicianEligible_sameDealershipAndSkills_returnsTrue() {
        assertTrue(EligibilityRules.technicianEligible(
                DEALERSHIP_A, DEALERSHIP_A, Set.of(SKILL_OIL, SKILL_DIESEL), List.of(SKILL_DIESEL)));
    }

    @Test
    void technicianEligible_wrongDealership_returnsFalse() {
        assertFalse(EligibilityRules.technicianEligible(
                DEALERSHIP_B, DEALERSHIP_A, Set.of(SKILL_OIL, SKILL_DIESEL), List.of(SKILL_OIL)));
    }

    @Test
    void bayEligible_supportsServiceTypeAndDealership_returnsTrue() {
        assertTrue(EligibilityRules.bayEligible(
                DEALERSHIP_A, DEALERSHIP_A, Set.of(SERVICE_TYPE), SERVICE_TYPE));
    }

    @Test
    void bayEligible_unsupportedServiceType_returnsFalse() {
        UUID otherType = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        assertFalse(EligibilityRules.bayEligible(
                DEALERSHIP_A, DEALERSHIP_A, Set.of(SERVICE_TYPE), otherType));
    }

    @Test
    void pairEligible_requiresSkillsAndBaySupport() {
        assertTrue(EligibilityRules.pairEligible(
                DEALERSHIP_A,
                SERVICE_TYPE,
                DEALERSHIP_A,
                Set.of(SKILL_OIL, SKILL_DIESEL),
                List.of(SKILL_OIL, SKILL_DIESEL),
                DEALERSHIP_A,
                Set.of(SERVICE_TYPE)));

        assertFalse(EligibilityRules.pairEligible(
                DEALERSHIP_A,
                SERVICE_TYPE,
                DEALERSHIP_A,
                Set.of(SKILL_OIL),
                List.of(SKILL_OIL, SKILL_DIESEL),
                DEALERSHIP_A,
                Set.of(SERVICE_TYPE)));
    }
}