package com.appointmentscheduler.scheduling.application;

/** FR-010c idempotency HTTP contract. */
public final class IdempotencyPolicy {

    public static final String REQUEST_HEADER = "Idempotency-Key";
    public static final int MAX_KEY_LENGTH = 128;

    private IdempotencyPolicy() {}
}