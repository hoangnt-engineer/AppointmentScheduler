package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentStatus;
import java.time.Instant;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<AppointmentEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppointmentEntity> findOneById(UUID id);

    @Query(
            value =
                    """
            SELECT EXISTS (
              SELECT 1
              FROM appointment a
              WHERE a.technician_id = :technicianId
                AND a.status = 'CONFIRMED'
                AND a.start_at < :endAt
                AND a.end_at + make_interval(mins => :turnoverMinutes) > :startAt
                AND (CAST(:excludeId AS uuid) IS NULL OR a.id <> CAST(:excludeId AS uuid))
            )
            """,
            nativeQuery = true)
    boolean existsConfirmedTechnicianOverlap(
            @Param("technicianId") UUID technicianId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("turnoverMinutes") int turnoverMinutes,
            @Param("excludeId") UUID excludeId);

    @Query(
            value =
                    """
            SELECT EXISTS (
              SELECT 1
              FROM appointment a
              WHERE a.service_bay_id = :serviceBayId
                AND a.status = 'CONFIRMED'
                AND a.start_at < :endAt
                AND a.end_at + make_interval(mins => :turnoverMinutes) > :startAt
                AND (CAST(:excludeId AS uuid) IS NULL OR a.id <> CAST(:excludeId AS uuid))
            )
            """,
            nativeQuery = true)
    boolean existsConfirmedServiceBayOverlap(
            @Param("serviceBayId") UUID serviceBayId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("turnoverMinutes") int turnoverMinutes,
            @Param("excludeId") UUID excludeId);

    @Query(
            """
            SELECT COUNT(a) > 0 FROM AppointmentEntity a
            WHERE a.vehicleId = :vehicleId
              AND a.status = 'CONFIRMED'
              AND a.startAt < :endAt
              AND a.endAt > :startAt
              AND (:excludeId IS NULL OR a.id <> :excludeId)
            """)
    boolean hasConfirmedVehicleOverlap(UUID vehicleId, Instant startAt, Instant endAt, UUID excludeId);

    default boolean hasConfirmedTechnicianOverlap(
            UUID technicianId, Instant startAt, Instant endAt, UUID excludeId, int turnoverMinutes) {
        return existsConfirmedTechnicianOverlap(
                technicianId, startAt, endAt, turnoverMinutes, excludeId);
    }

    default boolean hasConfirmedServiceBayOverlap(
            UUID serviceBayId, Instant startAt, Instant endAt, UUID excludeId, int turnoverMinutes) {
        return existsConfirmedServiceBayOverlap(
                serviceBayId, startAt, endAt, turnoverMinutes, excludeId);
    }

    @Query(
            value =
                    """
            SELECT a.technician_id AS technicianId,
                   a.service_bay_id AS serviceBayId,
                   a.start_at AS startAt,
                   a.end_at AS endAt
            FROM appointment a
            WHERE a.dealership_id = :dealershipId
              AND a.status = 'CONFIRMED'
              AND a.start_at < :windowEnd
              AND a.end_at + make_interval(mins => :turnoverMinutes) > :windowStart
            """,
            nativeQuery = true)
    List<ConfirmedAppointmentIntervalView> findConfirmedIntervalsByDealershipOverlapping(
            @Param("dealershipId") UUID dealershipId,
            @Param("windowStart") Instant windowStart,
            @Param("windowEnd") Instant windowEnd,
            @Param("turnoverMinutes") int turnoverMinutes);

    List<AppointmentEntity> findByCustomerIdOrderByStartAtAsc(UUID customerId);

    List<AppointmentEntity> findByCustomerIdAndStatusOrderByStartAtAsc(
            UUID customerId, AppointmentStatus status);
}