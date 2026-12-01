package com.appointmentscheduler.scheduling.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "booking_idempotency")
public class BookingIdempotencyEntity {

    @Id
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 64)
    private String requestFingerprint;

    @Column(name = "appointment_id", nullable = false)
    private UUID appointmentId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body", nullable = false, columnDefinition = "jsonb")
    private String responseBody;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected BookingIdempotencyEntity() {
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public UUID getAppointmentId() {
        return appointmentId;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public static BookingIdempotencyEntity create(
            String idempotencyKey,
            String requestFingerprint,
            UUID appointmentId,
            String responseBody,
            Instant createdAt) {
        BookingIdempotencyEntity entity = new BookingIdempotencyEntity();
        entity.idempotencyKey = idempotencyKey;
        entity.requestFingerprint = requestFingerprint;
        entity.appointmentId = appointmentId;
        entity.responseBody = responseBody;
        entity.createdAt = createdAt;
        entity.expiresAt = createdAt.plus(Duration.ofHours(24));
        return entity;
    }
}