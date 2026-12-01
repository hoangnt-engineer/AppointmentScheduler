package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.UUID;

@Entity
@Table(
        name = "service_type",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_service_type_dealership_code",
                        columnNames = {"dealership_id", "code"}))
public class ServiceTypeEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "dealership_id", nullable = false)
    private UUID dealershipId;

    @Column(name = "code", nullable = false, length = 64)
    private String code;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    protected ServiceTypeEntity() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getDealershipId() {
        return dealershipId;
    }

    public String getCode() {
        return code;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }
}