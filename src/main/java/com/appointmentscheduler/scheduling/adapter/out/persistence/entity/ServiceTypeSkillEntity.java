package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "service_type_skill")
@IdClass(ServiceTypeSkillId.class)
public class ServiceTypeSkillEntity {

    @Id
    @Column(name = "service_type_id", nullable = false)
    private UUID serviceTypeId;

    @Id
    @Column(name = "skill_id", nullable = false)
    private UUID skillId;

    protected ServiceTypeSkillEntity() {
    }

    public UUID getServiceTypeId() {
        return serviceTypeId;
    }

    public UUID getSkillId() {
        return skillId;
    }
}