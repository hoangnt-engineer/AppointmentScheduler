package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "dealership_opening_hours")
@IdClass(DealershipOpeningHoursId.class)
public class DealershipOpeningHoursEntity {

    @Id
    @Column(name = "dealership_id", nullable = false, updatable = false)
    private UUID dealershipId;

    @Id
    @Column(name = "day_of_week", nullable = false, updatable = false)
    private short dayOfWeek;

    @Column(name = "opens_at", nullable = false)
    private LocalTime opensAt;

    @Column(name = "closes_at", nullable = false)
    private LocalTime closesAt;

    protected DealershipOpeningHoursEntity() {}

    public UUID getDealershipId() {
        return dealershipId;
    }

    public short getDayOfWeek() {
        return dayOfWeek;
    }

    public LocalTime getOpensAt() {
        return opensAt;
    }

    public LocalTime getClosesAt() {
        return closesAt;
    }
}