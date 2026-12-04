package com.appointmentscheduler.scheduling.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** SK-02: {@link SchedulingPolicy} applies domain eligibility and overlap rules (no Spring). */
class SchedulingPolicyTest {

    private static final UUID DEALERSHIP = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID SERVICE_TYPE = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID TECH_A = UUID.fromString("e1111111-1111-1111-1111-111111111111");
    private static final UUID TECH_B = UUID.fromString("e2222222-2222-2222-2222-222222222222");
    private static final UUID BAY_1 = UUID.fromString("f1111111-1111-1111-1111-111111111111");
    private static final UUID BAY_2 = UUID.fromString("f2222222-2222-2222-2222-222222222222");
    private static final UUID SKILL_OIL = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SKILL_DIESEL = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private SchedulingPolicy policy;

    @BeforeEach
    void setUp() {
        policy = SchedulingPolicy.withTurnoverMinutes(0);
    }

    @Test
    void isPairEligible_skillGatedService_qualifiedTechnicianAndBay_returnsTrue() {
        boolean eligible = policy.isPairEligible(
                DEALERSHIP,
                SERVICE_TYPE,
                DEALERSHIP,
                Set.of(SKILL_OIL, SKILL_DIESEL),
                List.of(SKILL_OIL, SKILL_DIESEL),
                DEALERSHIP,
                Set.of(SERVICE_TYPE));

        assertTrue(eligible);
    }

    @Test
    void isPairEligible_technicianMissingOneRequiredSkill_returnsFalse() {
        boolean eligible = policy.isPairEligible(
                DEALERSHIP,
                SERVICE_TYPE,
                DEALERSHIP,
                Set.of(SKILL_OIL),
                List.of(SKILL_OIL, SKILL_DIESEL),
                DEALERSHIP,
                Set.of(SERVICE_TYPE));

        assertFalse(eligible);
    }

    @Test
    void isPairEligible_bayDoesNotSupportServiceType_returnsFalse() {
        UUID otherType = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        boolean eligible = policy.isPairEligible(
                DEALERSHIP,
                otherType,
                DEALERSHIP,
                Set.of(SKILL_OIL, SKILL_DIESEL),
                List.of(SKILL_DIESEL),
                DEALERSHIP,
                Set.of(SERVICE_TYPE));

        assertFalse(eligible);
    }

    @Test
    void intervalsOverlap_usesHalfOpenSemantics() {
        Instant t0 = Instant.parse("2026-06-01T10:00:00Z");
        Instant t1 = Instant.parse("2026-06-01T11:00:00Z");
        Instant t2 = Instant.parse("2026-06-01T12:00:00Z");

        assertTrue(policy.intervalsOverlap(new ServiceInterval(t0, t2), new ServiceInterval(t1, t2)));
        assertFalse(policy.intervalsOverlap(new ServiceInterval(t0, t1), new ServiceInterval(t1, t2)));
    }

    @Test
    void requireResourcesTogetherOrNeither_rejectsPartialPair() {
        UUID tech = TECH_A;
        assertThrows(
                SchedulingProblemException.class,
                () -> policy.requireResourcesTogetherOrNeither(tech, null));
        assertThrows(
                SchedulingProblemException.class,
                () -> policy.requireResourcesTogetherOrNeither(null, BAY_1));
    }

    @Test
    void requireResourcesTogetherOrNeither_acceptsBothOrNeither() {
        policy.requireResourcesTogetherOrNeither(TECH_A, BAY_1);
        policy.requireResourcesTogetherOrNeither(null, null);
    }

    @Test
    void withTurnoverMinutes_rejectsNegative() {
        assertThrows(IllegalArgumentException.class, () -> SchedulingPolicy.withTurnoverMinutes(-1));
    }

    @Test
    void selectLowestEligiblePair_picksLowestTechnicianThenBay() {
        List<TechnicianBayPair> pairs =
                List.of(new TechnicianBayPair(TECH_B, BAY_2), new TechnicianBayPair(TECH_A, BAY_2));

        Optional<TechnicianBayPair> selected = policy.selectLowestEligiblePair(pairs);

        assertEquals(Optional.of(new TechnicianBayPair(TECH_A, BAY_2)), selected);
    }

    @Test
    void overlapProbeStart_shiftsBackByTurnoverMinutes() {
        Instant start = Instant.parse("2030-01-01T10:00:00Z");
        SchedulingPolicy withTurnover = SchedulingPolicy.withTurnoverMinutes(15);

        assertEquals(start, SchedulingPolicy.withTurnoverMinutes(0).overlapProbeStart(start));
        assertEquals(Instant.parse("2030-01-01T09:45:00Z"), withTurnover.overlapProbeStart(start));
    }
}