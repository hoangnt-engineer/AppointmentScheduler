package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AppointmentRepository extends JpaRepository<AppointmentEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppointmentEntity> findOneById(UUID id);

    /**
     * Confirmed row overlaps candidate {@code [overlapProbeStart, candidateEnd)} on the technician.
     * For turnover after jobs, pass {@code overlapProbeStart = candidateStart − turnover} from {@link
     * com.appointmentscheduler.scheduling.application.SchedulingPolicy#overlapProbeStart}.
     */
    @Query(
            """
            SELECT COUNT(a) > 0 FROM AppointmentEntity a
            WHERE a.technicianId = :technicianId
              AND a.status = 'CONFIRMED'
              AND a.startAt < :candidateEnd
              AND a.endAt > :overlapProbeStart
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean hasConfirmedTechnicianOverlap(
            UUID technicianId, Instant candidateEnd, Instant overlapProbeStart, UUID excludeId);

    @Query(
            """
            SELECT COUNT(a) > 0 FROM AppointmentEntity a
            WHERE a.serviceBayId = :serviceBayId
              AND a.status = 'CONFIRMED'
              AND a.startAt < :candidateEnd
              AND a.endAt > :overlapProbeStart
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean hasConfirmedServiceBayOverlap(
            UUID serviceBayId, Instant candidateEnd, Instant overlapProbeStart, UUID excludeId);

    @Query(
            """
            SELECT COUNT(a) > 0 FROM AppointmentEntity a
            WHERE a.vehicleId = :vehicleId
              AND a.status = 'CONFIRMED'
              AND a.startAt < :candidateEnd
              AND a.endAt > :candidateStart
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean hasConfirmedVehicleOverlap(
            UUID vehicleId, Instant candidateStart, Instant candidateEnd, UUID excludeId);

    @Query(
            """
            SELECT a.technicianId AS technicianId,
                   a.serviceBayId AS serviceBayId,
                   a.startAt AS startAt,
                   a.endAt AS endAt
            FROM AppointmentEntity a
            WHERE a.dealershipId = :dealershipId
              AND a.status = 'CONFIRMED'
              AND a.startAt < :windowEnd
              AND a.endAt > :overlapProbeStart
            """)
    List<ConfirmedAppointmentIntervalView> findConfirmedIntervalsByDealershipOverlapping(
            UUID dealershipId, Instant overlapProbeStart, Instant windowEnd);

    List<AppointmentEntity> findByCustomerIdOrderByStartAtAsc(UUID customerId);

    List<AppointmentEntity> findByCustomerIdAndStatusOrderByStartAtAsc(
            UUID customerId, AppointmentStatus status);
}