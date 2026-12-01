package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class ServiceTypeSkillId implements Serializable {

    private UUID serviceTypeId;
    private UUID skillId;

    protected ServiceTypeSkillId() {
    }

    public ServiceTypeSkillId(UUID serviceTypeId, UUID skillId) {
        this.serviceTypeId = serviceTypeId;
        this.skillId = skillId;
    }

    public UUID getServiceTypeId() {
        return serviceTypeId;
    }

    public UUID getSkillId() {
        return skillId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServiceTypeSkillId that)) {
            return false;
        }
        return Objects.equals(serviceTypeId, that.serviceTypeId)
                && Objects.equals(skillId, that.skillId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(serviceTypeId, skillId);
    }
}