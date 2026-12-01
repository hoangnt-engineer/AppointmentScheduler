package com.appointmentscheduler.scheduling.application;

/** Idempotency row to persist after a successful booking commit (FR-010c). */
public record PendingIdempotencyRecord(String idempotencyKey, String requestFingerprint) {}