package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.DealershipOpeningHoursEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.DealershipOpeningHoursId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DealershipOpeningHoursRepository
        extends JpaRepository<DealershipOpeningHoursEntity, DealershipOpeningHoursId> {

    List<DealershipOpeningHoursEntity> findByDealershipIdOrderByDayOfWeekAsc(UUID dealershipId);
}