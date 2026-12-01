package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceBayEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
public interface ServiceBayRepository extends JpaRepository<ServiceBayEntity, UUID> {

    List<ServiceBayEntity> findByDealershipIdOrderByIdAsc(UUID dealershipId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ServiceBayEntity> findOneById(UUID id);
}