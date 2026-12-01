package com.appointmentscheduler.scheduling.application;

/** Active idempotency key and body fingerprint for an in-flight booking transaction. */
public record BookingIdempotencyContext(String idempotencyKey, String requestFingerprint) {}