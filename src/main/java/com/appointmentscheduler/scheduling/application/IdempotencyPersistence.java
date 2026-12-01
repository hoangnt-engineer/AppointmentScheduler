package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BookingIdempotencyEntity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class IdempotencyPersistence {

    private final BookingIdempotencyRepository bookingIdempotencyRepository;

    IdempotencyPersistence(BookingIdempotencyRepository bookingIdempotencyRepository) {
        this.bookingIdempotencyRepository = bookingIdempotencyRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void saveNew(
            String idempotencyKey,
            String requestFingerprint,
            UUID appointmentId,
            String responseBody,
            Instant now) {
        try {
            bookingIdempotencyRepository.save(
                    BookingIdempotencyEntity.create(
                            idempotencyKey, requestFingerprint, appointmentId, responseBody, now));
        } catch (DataIntegrityViolationException duplicateKey) {
            // Concurrent POSTs with the same key: one row wins; others read the stored replay.
        }
    }
}