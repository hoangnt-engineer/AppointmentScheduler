package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BookingIdempotencyEntity;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingIdempotencyRepository
        extends JpaRepository<BookingIdempotencyEntity, String> {

    Optional<BookingIdempotencyEntity> findByIdempotencyKey(String idempotencyKey);

    Optional<BookingIdempotencyEntity> findByIdempotencyKeyAndExpiresAtAfter(
            String idempotencyKey, Instant now);

    @Modifying
    @Query("DELETE FROM BookingIdempotencyEntity b WHERE b.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);

    @Modifying
    @Query("DELETE FROM BookingIdempotencyEntity b WHERE b.idempotencyKey = :key AND b.expiresAt < :now")
    int deleteExpiredByKey(@Param("key") String idempotencyKey, @Param("now") Instant now);
}