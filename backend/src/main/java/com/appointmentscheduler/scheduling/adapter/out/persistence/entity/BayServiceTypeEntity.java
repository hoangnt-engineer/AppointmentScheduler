package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "bay_service_type")
@IdClass(BayServiceTypeId.class)
public class BayServiceTypeEntity {

    @Id
    @Column(name = "service_bay_id", nullable = false)
    private UUID serviceBayId;

    @Id
    @Column(name = "service_type_id", nullable = false)
    private UUID serviceTypeId;

    protected BayServiceTypeEntity() {
    }

    public UUID getServiceBayId() {
        return serviceBayId;
    }

    public UUID getServiceTypeId() {
        return serviceTypeId;
    }
}