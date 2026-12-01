package com.appointmentscheduler.scheduling.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import com.appointmentscheduler.support.DemoIds;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F2-26 / US1 #5: auto-assign picks lowest {@code technicianId}, then lowest {@code serviceBayId} (no Spring). */
class AutoAssignTieBreakTest {

    private SchedulingPolicy policy;

    @BeforeEach
    void setUp() {
        policy = SchedulingPolicy.withTurnoverMinutes(0);
    }

    @Test
    void demoSeedFourFreePairs_selectsLowestTechnicianThenBay() {
        List<TechnicianBayPair> pairs =
                List.of(
                        new TechnicianBayPair(DemoIds.TECHNICIAN_2, DemoIds.BAY_2),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_2, DemoIds.BAY_1),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_2),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1));

        Optional<TechnicianBayPair> selected = policy.selectLowestEligiblePair(pairs);

        assertEquals(
                Optional.of(new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1)), selected);
    }

    @Test
    void sameTechnicianDifferentBays_picksLowerBayUuid() {
        List<TechnicianBayPair> pairs =
                List.of(
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_2),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1));

        Optional<TechnicianBayPair> selected = policy.selectLowestEligiblePair(pairs);

        assertEquals(
                Optional.of(new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1)), selected);
    }

    @Test
    void emptyEligibleList_returnsEmpty() {
        assertTrue(policy.selectLowestEligiblePair(List.of()).isEmpty());
    }
}