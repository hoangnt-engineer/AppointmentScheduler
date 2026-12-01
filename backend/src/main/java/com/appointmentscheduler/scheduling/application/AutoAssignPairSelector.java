package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.config.SchedulingProperties;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Chooses one eligible free pair for auto-assign. {@link AutoAssignStrategy#LEAST_LOADED} mimics shop
 * load balancing; {@link AutoAssignStrategy#RANDOM} spreads hot-slot attempts across pairs.
 */
@Component
public class AutoAssignPairSelector {

    private final SchedulingProperties schedulingProperties;
    private final RandomGenerator random;

    @Autowired
    public AutoAssignPairSelector(SchedulingProperties schedulingProperties) {
        this(schedulingProperties, RandomGenerator.getDefault());
    }

    public AutoAssignPairSelector(SchedulingProperties schedulingProperties, RandomGenerator random) {
        this.schedulingProperties = Objects.requireNonNull(schedulingProperties);
        this.random = Objects.requireNonNull(random);
    }

    public Optional<TechnicianBayPair> selectForBooking(
            List<TechnicianBayPair> eligibleFreePairs, ToIntFunction<TechnicianBayPair> workload) {
        return select(eligibleFreePairs, null, workload);
    }

    public Optional<TechnicianBayPair> selectForAvailability(
            List<TechnicianBayPair> eligibleFreePairs, long stableSeed, ToIntFunction<TechnicianBayPair> workload) {
        return select(eligibleFreePairs, stableSeed, workload);
    }

    private Optional<TechnicianBayPair> select(
            List<TechnicianBayPair> eligibleFreePairs, Long stableSeed, ToIntFunction<TechnicianBayPair> workload) {
        if (eligibleFreePairs.isEmpty()) {
            return Optional.empty();
        }
        return switch (schedulingProperties.autoAssignStrategy()) {
            case LOWEST -> eligibleFreePairs.stream().min(SchedulingPolicy.LOWEST_PAIR_ORDER);
            case LEAST_LOADED -> eligibleFreePairs.stream()
                    .min(Comparator.comparingInt(workload)
                            .thenComparing(SchedulingPolicy.LOWEST_PAIR_ORDER));
            case RANDOM -> {
                RandomGenerator generator = stableSeed != null ? new SplittableRandom(stableSeed) : random;
                yield Optional.of(
                        eligibleFreePairs.get(generator.nextInt(eligibleFreePairs.size())));
            }
        };
    }
}