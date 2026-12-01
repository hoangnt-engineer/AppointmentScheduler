package com.appointmentscheduler.scheduling.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.appointmentscheduler.config.SchedulingProperties;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import com.appointmentscheduler.support.DemoIds;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class AutoAssignPairSelectorTest {

    @Test
    void randomStrategy_spreadsAcrossEligiblePairs() {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setAutoAssignStrategy(AutoAssignStrategy.RANDOM);
        AutoAssignPairSelector selector =
                new AutoAssignPairSelector(properties, new SplittableRandom(42L));

        List<TechnicianBayPair> pairs =
                List.of(
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_2),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_2, DemoIds.BAY_1),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_2, DemoIds.BAY_2));

        var seen =
                java.util.stream.IntStream.range(0, 40)
                        .mapToObj(
                                i ->
                                        selector.selectForBooking(
                                                pairs, pair -> pair.technicianId().hashCode()))
                        .filter(java.util.Optional::isPresent)
                        .map(java.util.Optional::get)
                        .collect(java.util.stream.Collectors.toSet());

        assertThat(seen).hasSizeGreaterThan(1);
    }

    @Test
    void leastLoaded_prefersLowerWorkload() {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setAutoAssignStrategy(AutoAssignStrategy.LEAST_LOADED);
        AutoAssignPairSelector selector = new AutoAssignPairSelector(properties);

        List<TechnicianBayPair> pairs =
                List.of(
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_2, DemoIds.BAY_2));

        TechnicianBayPair picked =
                selector.selectForBooking(
                                pairs,
                                pair -> pair.technicianId().equals(DemoIds.TECHNICIAN_1) ? 10 : 1)
                        .orElseThrow();

        assertThat(picked.technicianId()).isEqualTo(DemoIds.TECHNICIAN_2);
    }

    @Test
    void stableSeed_returnsSamePairForSameSeed() {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setAutoAssignStrategy(AutoAssignStrategy.RANDOM);
        AutoAssignPairSelector selector = new AutoAssignPairSelector(properties);

        List<TechnicianBayPair> pairs =
                List.of(
                        new TechnicianBayPair(DemoIds.TECHNICIAN_1, DemoIds.BAY_1),
                        new TechnicianBayPair(DemoIds.TECHNICIAN_2, DemoIds.BAY_2));
        long seed = 1_703_000_000_000L;

        TechnicianBayPair first =
                selector.selectForAvailability(pairs, seed, pair -> 0).orElseThrow();
        TechnicianBayPair second =
                selector.selectForAvailability(pairs, seed, pair -> 0).orElseThrow();

        assertThat(second).isEqualTo(first);
    }
}