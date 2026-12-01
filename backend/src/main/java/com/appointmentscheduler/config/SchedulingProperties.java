package com.appointmentscheduler.config;

import com.appointmentscheduler.scheduling.application.AutoAssignStrategy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "scheduling")
public class SchedulingProperties {

    private int turnoverMinutes = 0;
    private AutoAssignStrategy autoAssignStrategy = AutoAssignStrategy.LEAST_LOADED;
    private boolean rateLimitEnabled = true;
    private int rateLimitBookPostPerMinute = 60;
    private int rateLimitAvailabilityGetPerMinute = 120;
    private boolean enforceOpeningHours = false;
    private boolean enforceCustomerScopedAccess = false;
    private long idempotencyPurgeMs = 3_600_000L;

    public int turnoverMinutes() {
        return turnoverMinutes;
    }

    public void setTurnoverMinutes(int turnoverMinutes) {
        this.turnoverMinutes = turnoverMinutes;
    }

    public AutoAssignStrategy autoAssignStrategy() {
        return autoAssignStrategy;
    }

    public void setAutoAssignStrategy(AutoAssignStrategy autoAssignStrategy) {
        this.autoAssignStrategy =
                autoAssignStrategy != null ? autoAssignStrategy : AutoAssignStrategy.LEAST_LOADED;
    }

    public boolean rateLimitEnabled() {
        return rateLimitEnabled;
    }

    public void setRateLimitEnabled(boolean rateLimitEnabled) {
        this.rateLimitEnabled = rateLimitEnabled;
    }

    public int rateLimitBookPostPerMinute() {
        return rateLimitBookPostPerMinute;
    }

    public void setRateLimitBookPostPerMinute(int rateLimitBookPostPerMinute) {
        this.rateLimitBookPostPerMinute = Math.max(1, rateLimitBookPostPerMinute);
    }

    public int rateLimitAvailabilityGetPerMinute() {
        return rateLimitAvailabilityGetPerMinute;
    }

    public void setRateLimitAvailabilityGetPerMinute(int rateLimitAvailabilityGetPerMinute) {
        this.rateLimitAvailabilityGetPerMinute = Math.max(1, rateLimitAvailabilityGetPerMinute);
    }

    public boolean enforceOpeningHours() {
        return enforceOpeningHours;
    }

    public void setEnforceOpeningHours(boolean enforceOpeningHours) {
        this.enforceOpeningHours = enforceOpeningHours;
    }

    public boolean enforceCustomerScopedAccess() {
        return enforceCustomerScopedAccess;
    }

    public void setEnforceCustomerScopedAccess(boolean enforceCustomerScopedAccess) {
        this.enforceCustomerScopedAccess = enforceCustomerScopedAccess;
    }

    public long idempotencyPurgeMs() {
        return idempotencyPurgeMs;
    }

    public void setIdempotencyPurgeMs(long idempotencyPurgeMs) {
        this.idempotencyPurgeMs = idempotencyPurgeMs;
    }
}