package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.scheduling.adapter.out.persistence.BookingIdempotencyRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** T080 — purge expired idempotency rows (24h retention). */
@Component
public class IdempotencyPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyPurgeJob.class);

    private final Clock clock;
    private final BookingIdempotencyRepository bookingIdempotencyRepository;

    public IdempotencyPurgeJob(Clock clock, BookingIdempotencyRepository bookingIdempotencyRepository) {
        this.clock = clock;
        this.bookingIdempotencyRepository = bookingIdempotencyRepository;
    }

    @Scheduled(fixedDelayString = "${scheduling.idempotency-purge-ms:3600000}")
    @Transactional
    public void purgeExpired() {
        int removed = bookingIdempotencyRepository.deleteExpiredBefore(clock.instant());
        if (removed > 0) {
            log.info("Purged {} expired idempotency records", removed);
        }
    }
}