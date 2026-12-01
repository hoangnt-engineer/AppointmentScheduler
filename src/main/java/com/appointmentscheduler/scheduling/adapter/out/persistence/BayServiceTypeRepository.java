package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BayServiceTypeEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BayServiceTypeId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BayServiceTypeRepository
        extends JpaRepository<BayServiceTypeEntity, BayServiceTypeId> {

    List<BayServiceTypeEntity> findByServiceTypeId(UUID serviceTypeId);

    boolean existsByServiceBayIdAndServiceTypeId(UUID serviceBayId, UUID serviceTypeId);
}