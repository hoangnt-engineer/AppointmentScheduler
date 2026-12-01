package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.SkillEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillRepository extends JpaRepository<SkillEntity, UUID> {}