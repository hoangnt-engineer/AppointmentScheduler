package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<AppointmentEntity, UUID> {

    @Query(
            """
            SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
            FROM AppointmentEntity a
            WHERE a.technicianId = :technicianId
              AND a.status = :status
              AND a.startAt < :endAt
              AND a.endAt > :startAt
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean existsTechnicianOverlap(
            @Param("technicianId") UUID technicianId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("status") AppointmentStatus status,
            @Param("excludeId") UUID excludeId);

    @Query(
            """
            SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
            FROM AppointmentEntity a
            WHERE a.serviceBayId = :serviceBayId
              AND a.status = :status
              AND a.startAt < :endAt
              AND a.endAt > :startAt
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean existsServiceBayOverlap(
            @Param("serviceBayId") UUID serviceBayId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("status") AppointmentStatus status,
            @Param("excludeId") UUID excludeId);

    default boolean hasConfirmedTechnicianOverlap(
            UUID technicianId, Instant startAt, Instant endAt, UUID excludeId) {
        return existsTechnicianOverlap(
                technicianId, startAt, endAt, AppointmentStatus.CONFIRMED, excludeId);
    }

    default boolean hasConfirmedServiceBayOverlap(
            UUID serviceBayId, Instant startAt, Instant endAt, UUID excludeId) {
        return existsServiceBayOverlap(
                serviceBayId, startAt, endAt, AppointmentStatus.CONFIRMED, excludeId);
    }

    @Query(
            """
            SELECT a.technicianId AS technicianId,
                   a.serviceBayId AS serviceBayId,
                   a.startAt AS startAt,
                   a.endAt AS endAt
            FROM AppointmentEntity a
            WHERE a.dealershipId = :dealershipId
              AND a.status = :status
              AND a.startAt < :windowEnd
              AND a.endAt > :windowStart
            """)
    List<ConfirmedAppointmentIntervalView> findConfirmedIntervalsByDealershipOverlapping(
            @Param("dealershipId") UUID dealershipId,
            @Param("windowStart") Instant windowStart,
            @Param("windowEnd") Instant windowEnd,
            @Param("status") AppointmentStatus status);

    default List<ConfirmedAppointmentIntervalView> findConfirmedIntervalsByDealershipOverlapping(
            UUID dealershipId, Instant windowStart, Instant windowEnd) {
        return findConfirmedIntervalsByDealershipOverlapping(
                dealershipId, windowStart, windowEnd, AppointmentStatus.CONFIRMED);
    }
}