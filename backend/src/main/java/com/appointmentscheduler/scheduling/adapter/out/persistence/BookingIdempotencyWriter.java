package com.appointmentscheduler.scheduling.adapter.out.persistence;

import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BookingIdempotencyEntity;
import com.appointmentscheduler.scheduling.application.SchedulingProblemException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Persists idempotency rows in the booking transaction so locked followers can replay before a second row. */
@Component
public class BookingIdempotencyWriter {

    private final BookingIdempotencyRepository bookingIdempotencyRepository;

    public BookingIdempotencyWriter(BookingIdempotencyRepository bookingIdempotencyRepository) {
        this.bookingIdempotencyRepository = bookingIdempotencyRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void insertRecord(
            String idempotencyKey,
            String requestFingerprint,
            UUID appointmentId,
            String responseBodyJson,
            Instant recordedAt) {
        try {
            bookingIdempotencyRepository.save(
                    BookingIdempotencyEntity.create(
                            idempotencyKey, requestFingerprint, appointmentId, responseBodyJson, recordedAt));
        } catch (DataIntegrityViolationException duplicateKey) {
            BookingIdempotencyEntity existing =
                    bookingIdempotencyRepository
                            .findByIdempotencyKey(idempotencyKey)
                            .orElseThrow(() -> duplicateKey);
            if (!existing.getRequestFingerprint().equals(requestFingerprint)) {
                throw SchedulingProblemException.idempotencyKeyReused(
                        "Idempotency-Key was already used with a different request body");
            }
            // Concurrent POSTs with the same key: one row wins; others read the stored replay.
        }
    }
}