package com.appointmentscheduler.scheduling.adapter.out.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/** Serializes idempotent booking attempts per key (FR-010c concurrent same-key). */
@Component
public class BookingIdempotencyLocker {

    @PersistenceContext
    private EntityManager entityManager;

    public void lockForCurrentTransaction(String idempotencyKey) {
        entityManager
                .createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                .setParameter(1, idempotencyKey)
                .getSingleResult();
    }
}