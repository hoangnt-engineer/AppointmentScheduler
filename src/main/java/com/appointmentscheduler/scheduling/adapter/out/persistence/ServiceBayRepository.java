package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.ServiceBayEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServiceBayRepository extends JpaRepository<ServiceBayEntity, UUID> {

    List<ServiceBayEntity> findByDealershipIdOrderByIdAsc(UUID dealershipId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM ServiceBayEntity b WHERE b.id = :id")
    Optional<ServiceBayEntity> findByIdForUpdate(@Param("id") UUID id);
}