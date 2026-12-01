package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class TechnicianSkillId implements Serializable {

    private UUID technicianId;
    private UUID skillId;

    protected TechnicianSkillId() {
    }

    public TechnicianSkillId(UUID technicianId, UUID skillId) {
        this.technicianId = technicianId;
        this.skillId = skillId;
    }

    public UUID getTechnicianId() {
        return technicianId;
    }

    public UUID getSkillId() {
        return skillId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TechnicianSkillId that)) {
            return false;
        }
        return Objects.equals(technicianId, that.technicianId)
                && Objects.equals(skillId, that.skillId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(technicianId, skillId);
    }
}