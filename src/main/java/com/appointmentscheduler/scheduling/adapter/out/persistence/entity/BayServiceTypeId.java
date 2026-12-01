package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class BayServiceTypeId implements Serializable {

    private UUID serviceBayId;
    private UUID serviceTypeId;

    protected BayServiceTypeId() {
    }

    public BayServiceTypeId(UUID serviceBayId, UUID serviceTypeId) {
        this.serviceBayId = serviceBayId;
        this.serviceTypeId = serviceTypeId;
    }

    public UUID getServiceBayId() {
        return serviceBayId;
    }

    public UUID getServiceTypeId() {
        return serviceTypeId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BayServiceTypeId that)) {
            return false;
        }
        return Objects.equals(serviceBayId, that.serviceBayId)
                && Objects.equals(serviceTypeId, that.serviceTypeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(serviceBayId, serviceTypeId);
    }
}