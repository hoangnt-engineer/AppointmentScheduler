package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.in.web.dto.AppointmentResponse;
import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.AppointmentEntity;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BookingIdempotencyEntity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** FR-010c booking idempotency: fingerprint, replay, persist after successful commit. */
@Service
public class IdempotencyService {

    private static final int CONFLICT_REPLAY_ATTEMPTS = 40;
    private static final Duration CONFLICT_REPLAY_PAUSE = Duration.ofMillis(25);

    private final BookingIdempotencyRepository bookingIdempotencyRepository;
    private final IdempotencyPersistence idempotencyPersistence;
    private final ObjectMapper objectMapper;

    public IdempotencyService(
            BookingIdempotencyRepository bookingIdempotencyRepository,
            IdempotencyPersistence idempotencyPersistence,
            ObjectMapper objectMapper) {
        this.bookingIdempotencyRepository = bookingIdempotencyRepository;
        this.idempotencyPersistence = idempotencyPersistence;
        this.objectMapper = objectMapper;
    }

    public String fingerprint(BookAppointmentCommand command) {
        return BookingRequestFingerprint.sha256Hex(command);
    }

    public Optional<String> findReplayBody(String idempotencyKey, String requestFingerprint) {
        return findActiveRecord(idempotencyKey)
                .filter(record -> record.getRequestFingerprint().equals(requestFingerprint))
                .map(BookingIdempotencyEntity::getResponseBody);
    }

    public void assertKeyNotReusedWithDifferentBody(String idempotencyKey, String requestFingerprint) {
        findActiveRecord(idempotencyKey)
                .filter(record -> !record.getRequestFingerprint().equals(requestFingerprint))
                .ifPresent(
                        ignored -> {
                            throw new SchedulingProblemException(
                                    HttpStatus.BAD_REQUEST,
                                    "IDEMPOTENCY_KEY_REUSED",
                                    "Idempotency-Key was already used with a different request body");
                        });
    }

  public void registerRecordAfterCommit(
            String idempotencyKey,
            String requestFingerprint,
            AppointmentEntity bookedAppointment,
            String responseBodyJson) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException(
                    "Idempotency record must be scheduled within the booking transaction");
        }
        UUID appointmentId = bookedAppointment.getId();
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        idempotencyPersistence.saveNew(
                                idempotencyKey,
                                requestFingerprint,
                                appointmentId,
                                responseBodyJson,
                                Instant.now());
                    }
                });
    }

    public Optional<String> awaitReplayAfterConflict(String idempotencyKey, String requestFingerprint) {
        for (int attempt = 0; attempt < CONFLICT_REPLAY_ATTEMPTS; attempt++) {
            Optional<String> replay = findReplayBody(idempotencyKey, requestFingerprint);
            if (replay.isPresent()) {
                return replay;
            }
            pause(CONFLICT_REPLAY_PAUSE);
        }
        return Optional.empty();
    }

    public String serializeResponse(AppointmentResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize appointment response", e);
        }
    }

    private Optional<BookingIdempotencyEntity> findActiveRecord(String idempotencyKey) {
        return bookingIdempotencyRepository.findByIdempotencyKeyAndExpiresAtAfter(
                idempotencyKey, Instant.now());
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for idempotent replay", e);
        }
    }

}