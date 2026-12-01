package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyLocker;
import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyRepository;
import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyWriter;
import com.appointmentscheduler.scheduling.adapter.out.persistence.entity.BookingIdempotencyEntity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-010c booking idempotency: fingerprint, replay, persist after successful commit. */
@Service
public class IdempotencyService {

    private static final int CONFLICT_REPLAY_ATTEMPTS = 8;
    private static final Duration CONFLICT_REPLAY_INITIAL_PAUSE = Duration.ofMillis(5);
    private static final Duration CONFLICT_REPLAY_MAX_PAUSE = Duration.ofMillis(50);

    private final Clock clock;
    private final BookingIdempotencyLocker bookingIdempotencyLocker;
    private final BookingIdempotencyRepository bookingIdempotencyRepository;
    private final BookingIdempotencyWriter bookingIdempotencyWriter;
    private final ObjectMapper objectMapper;

    public IdempotencyService(
            Clock clock,
            BookingIdempotencyLocker bookingIdempotencyLocker,
            BookingIdempotencyRepository bookingIdempotencyRepository,
            BookingIdempotencyWriter bookingIdempotencyWriter,
            ObjectMapper objectMapper) {
        this.clock = clock;
        this.bookingIdempotencyLocker = bookingIdempotencyLocker;
        this.bookingIdempotencyRepository = bookingIdempotencyRepository;
        this.bookingIdempotencyWriter = bookingIdempotencyWriter;
        this.objectMapper = objectMapper;
    }

    /** Transaction-scoped lock, then reject fingerprint mismatch and replay if already committed (FR-010c). */
    @Transactional
    public Optional<String> claimOrGetReplay(String idempotencyKey, String requestFingerprint) {
        bookingIdempotencyLocker.lockForCurrentTransaction(idempotencyKey);
        bookingIdempotencyRepository.deleteExpiredByKey(idempotencyKey, clock.instant());
        rejectMismatchedFingerprint(idempotencyKey, requestFingerprint);
        return findCachedResponseBody(idempotencyKey, requestFingerprint);
    }

    public String computeRequestFingerprint(BookAppointmentCommand command) {
        return BookingRequestFingerprint.sha256Hex(command);
    }

    /** Cancel fingerprint is the appointment id (FR-018b; no request body). */
    public String computeCancelRequestFingerprint(UUID appointmentId) {
        return appointmentId.toString();
    }

    public Optional<String> findCachedResponseBody(String idempotencyKey, String requestFingerprint) {
        return findNonExpiredRecord(idempotencyKey)
                .filter(stored -> stored.getRequestFingerprint().equals(requestFingerprint))
                .map(BookingIdempotencyEntity::getResponseBody);
    }

    @Transactional
    public void prepareIdempotencyKey(String idempotencyKey, String requestFingerprint) {
        bookingIdempotencyRepository.deleteExpiredByKey(idempotencyKey, clock.instant());
        rejectMismatchedFingerprint(idempotencyKey, requestFingerprint);
    }

    public void rejectMismatchedFingerprint(String idempotencyKey, String requestFingerprint) {
        bookingIdempotencyRepository
                .findByIdempotencyKey(idempotencyKey)
                .filter(stored -> !stored.getRequestFingerprint().equals(requestFingerprint))
                .ifPresent(
                        ignored -> {
                            throw SchedulingProblemException.idempotencyKeyReused(
                                    "Idempotency-Key was already used with a different request body");
                        });
    }

    public void persistSuccessRecord(
            String idempotencyKey,
            String requestFingerprint,
            UUID appointmentId,
            String responseBodyJson) {
        bookingIdempotencyWriter.insertRecord(
                idempotencyKey, requestFingerprint, appointmentId, responseBodyJson, clock.instant());
    }

    public Optional<String> awaitReplayAfterConflict(String idempotencyKey, String requestFingerprint) {
        Optional<String> immediate = findCachedResponseBody(idempotencyKey, requestFingerprint);
        if (immediate.isPresent()) {
            return immediate;
        }
        Duration pause = CONFLICT_REPLAY_INITIAL_PAUSE;
        for (int attempt = 0; attempt < CONFLICT_REPLAY_ATTEMPTS; attempt++) {
            if (!pause(pause)) {
                return Optional.empty();
            }
            Optional<String> cachedBody = findCachedResponseBody(idempotencyKey, requestFingerprint);
            if (cachedBody.isPresent()) {
                return cachedBody;
            }
            pause = pause.multipliedBy(2);
            if (pause.compareTo(CONFLICT_REPLAY_MAX_PAUSE) > 0) {
                pause = CONFLICT_REPLAY_MAX_PAUSE;
            }
        }
        return Optional.empty();
    }

    public String serializeResponse(BookedAppointment response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize appointment response", exception);
        }
    }

    public String serializeAppointmentList(List<BookedAppointment> appointments) {
        try {
            return objectMapper.writeValueAsString(Map.of("appointments", appointments));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize appointment list response", exception);
        }
    }

    private Optional<BookingIdempotencyEntity> findNonExpiredRecord(String idempotencyKey) {
        return bookingIdempotencyRepository.findByIdempotencyKeyAndExpiresAtAfter(
                idempotencyKey, clock.instant());
    }

    private static boolean pause(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}