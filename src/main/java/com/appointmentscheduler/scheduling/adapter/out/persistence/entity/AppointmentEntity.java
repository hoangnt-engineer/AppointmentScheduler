package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "appointment")
public class AppointmentEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "dealership_id", nullable = false)
    private UUID dealershipId;

    @Column(name = "service_type_id", nullable = false)
    private UUID serviceTypeId;

    @Column(name = "technician_id", nullable = false)
    private UUID technicianId;

    @Column(name = "service_bay_id", nullable = false)
    private UUID serviceBayId;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private AppointmentStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AppointmentEntity() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getDealershipId() {
        return dealershipId;
    }

    public UUID getServiceTypeId() {
        return serviceTypeId;
    }

    public UUID getTechnicianId() {
        return technicianId;
    }

    public UUID getServiceBayId() {
        return serviceBayId;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public static AppointmentEntity createConfirmed(
            UUID customerId,
            UUID vehicleId,
            UUID dealershipId,
            UUID serviceTypeId,
            UUID technicianId,
            UUID serviceBayId,
            Instant startAt,
            Instant endAt,
            Instant createdAt) {
        AppointmentEntity entity = new AppointmentEntity();
        entity.id = UUID.randomUUID();
        entity.customerId = customerId;
        entity.vehicleId = vehicleId;
        entity.dealershipId = dealershipId;
        entity.serviceTypeId = serviceTypeId;
        entity.technicianId = technicianId;
        entity.serviceBayId = serviceBayId;
        entity.startAt = startAt;
        entity.endAt = endAt;
        entity.status = AppointmentStatus.CONFIRMED;
        entity.createdAt = createdAt;
        return entity;
    }

    public void markCancelled() {
        this.status = AppointmentStatus.CANCELLED;
    }

    public void reschedule(
            Instant startAt, Instant endAt, UUID technicianId, UUID serviceBayId) {
        this.startAt = startAt;
        this.endAt = endAt;
        this.technicianId = technicianId;
        this.serviceBayId = serviceBayId;
        this.status = AppointmentStatus.CONFIRMED;
    }
}