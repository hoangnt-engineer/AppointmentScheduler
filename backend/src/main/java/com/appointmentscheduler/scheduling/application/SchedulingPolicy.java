package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.config.SchedulingProperties;
import com.appointmentscheduler.scheduling.domain.EligibilityRules;
import com.appointmentscheduler.scheduling.domain.IntervalOverlap;
import com.appointmentscheduler.scheduling.domain.ServiceInterval;
import com.appointmentscheduler.scheduling.domain.ShopHours;
import com.appointmentscheduler.scheduling.domain.TechnicianBayPair;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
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

    private static final Duration START_TIME_CLOCK_SKEW = Duration.ofMinutes(1);

    public static final Comparator<TechnicianBayPair> LOWEST_PAIR_ORDER =
            Comparator.comparing(TechnicianBayPair::technicianId)
                    .thenComparing(TechnicianBayPair::serviceBayId);

    private final Clock clock;
    private final int turnoverMinutes;
    private final boolean enforceOpeningHours;

    public SchedulingPolicy(SchedulingProperties schedulingProperties, Clock clock) {
        Objects.requireNonNull(schedulingProperties, "schedulingProperties");
        Objects.requireNonNull(clock, "clock");
        int minutes = schedulingProperties.turnoverMinutes();
        if (minutes < 0) {
            throw new IllegalArgumentException("turnoverMinutes must not be negative");
        }
        this.clock = clock;
        this.turnoverMinutes = minutes;
        this.enforceOpeningHours = schedulingProperties.enforceOpeningHours();
    }

    /** Unit tests and in-memory availability indexes. */
    public static SchedulingPolicy withTurnoverMinutes(int turnoverMinutes) {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setTurnoverMinutes(turnoverMinutes);
        return new SchedulingPolicy(properties, Clock.systemUTC());
    }

    public static SchedulingPolicy withTurnoverAndOpeningHours(int turnoverMinutes, boolean enforceOpeningHours) {
        SchedulingProperties properties = new SchedulingProperties();
        properties.setTurnoverMinutes(turnoverMinutes);
        properties.setEnforceOpeningHours(enforceOpeningHours);
        return new SchedulingPolicy(properties, Clock.systemUTC());
    }

    public void requireStartTimeBookable(Instant startTime) {
        Objects.requireNonNull(startTime, "startTime");
        if (!isStartTimeBookable(startTime)) {
            throw SchedulingProblemException.validationError("startTime must not be in the past");
        }
    }

    public boolean isStartTimeBookable(Instant startTime) {
        Objects.requireNonNull(startTime, "startTime");
        Instant earliestAllowed = clock.instant().minus(START_TIME_CLOCK_SKEW);
        return !startTime.isBefore(earliestAllowed);
    }

    public int turnoverMinutes() {
        return turnoverMinutes;
    }

    /** Start of the probe window for technician/bay overlap (accounts for post-job turnover). */
    public Instant overlapProbeStart(Instant candidateStart) {
        Objects.requireNonNull(candidateStart, "candidateStart");
        if (turnoverMinutes == 0) {
            return candidateStart;
        }
        return candidateStart.minus(turnoverMinutes, ChronoUnit.MINUTES);
    }

    public boolean enforceOpeningHours() {
        return enforceOpeningHours;
    }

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

    /** Effective busy time on a resource after a confirmed job, including turnover (FR-025). */
    public ServiceInterval effectiveBusyInterval(ServiceInterval bookedInterval) {
        Objects.requireNonNull(bookedInterval, "bookedInterval");
        if (turnoverMinutes == 0) {
            return bookedInterval;
        }
        return new ServiceInterval(bookedInterval.start(), bookedInterval.end().plusSeconds(turnoverMinutes * 60L));
    }

    public boolean isIntervalWithinShopHours(ZoneId zoneId, ShopHours shopHours, ServiceInterval interval) {
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(shopHours, "shopHours");
        Objects.requireNonNull(interval, "interval");
        if (!enforceOpeningHours) {
            return true;
        }
        return shopHours.containsEntireInterval(zoneId, interval);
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