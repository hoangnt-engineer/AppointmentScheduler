package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "technician_skill")
@IdClass(TechnicianSkillId.class)
public class TechnicianSkillEntity {

    @Id
    @Column(name = "technician_id", nullable = false)
    private UUID technicianId;

    @Id
    @Column(name = "skill_id", nullable = false)
    private UUID skillId;

    protected TechnicianSkillEntity() {
    }

    public UUID getTechnicianId() {
        return technicianId;
    }

    public UUID getSkillId() {
        return skillId;
    }
}