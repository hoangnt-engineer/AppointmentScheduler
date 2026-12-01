package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(
        name = "vehicle",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_vehicle_dealership_vin",
                        columnNames = {"dealership_id", "vin"}))
public class VehicleEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "dealership_id", nullable = false)
    private UUID dealershipId;

    @Column(name = "vin", nullable = false, length = 17)
    private String vin;

    protected VehicleEntity() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getDealershipId() {
        return dealershipId;
    }

    public String getVin() {
        return vin;
    }
}