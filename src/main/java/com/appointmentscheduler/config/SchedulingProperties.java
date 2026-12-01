package com.appointmentscheduler.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "scheduling")
public class SchedulingProperties {

    private int turnoverMinutes = 0;
    private boolean enforceOpeningHours = false;
    private boolean enforceCustomerScopedAccess = false;
    private long idempotencyPurgeMs = 3_600_000L;

    public int turnoverMinutes() {
        return turnoverMinutes;
    }

    public void setTurnoverMinutes(int turnoverMinutes) {
        this.turnoverMinutes = turnoverMinutes;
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