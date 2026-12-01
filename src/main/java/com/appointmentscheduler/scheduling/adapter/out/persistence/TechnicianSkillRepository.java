package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianSkillEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.TechnicianSkillId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechnicianSkillRepository
        extends JpaRepository<TechnicianSkillEntity, TechnicianSkillId> {

    List<TechnicianSkillEntity> findByTechnicianId(UUID technicianId);

    List<TechnicianSkillEntity> findByTechnicianIdIn(Collection<UUID> technicianIds);
}