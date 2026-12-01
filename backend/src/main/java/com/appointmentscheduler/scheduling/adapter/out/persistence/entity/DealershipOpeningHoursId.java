package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class DealershipOpeningHoursId implements Serializable {

    private UUID dealershipId;
    private short dayOfWeek;

    protected DealershipOpeningHoursId() {}

    public DealershipOpeningHoursId(UUID dealershipId, short dayOfWeek) {
        this.dealershipId = dealershipId;
        this.dayOfWeek = dayOfWeek;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DealershipOpeningHoursId that)) {
            return false;
        }
        return dayOfWeek == that.dayOfWeek && Objects.equals(dealershipId, that.dealershipId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(dealershipId, dayOfWeek);
    }
}