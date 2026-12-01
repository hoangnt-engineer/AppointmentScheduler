package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeSkillEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceTypeSkillId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceTypeSkillRepository
        extends JpaRepository<ServiceTypeSkillEntity, ServiceTypeSkillId> {

    List<ServiceTypeSkillEntity> findByServiceTypeId(UUID serviceTypeId);
}