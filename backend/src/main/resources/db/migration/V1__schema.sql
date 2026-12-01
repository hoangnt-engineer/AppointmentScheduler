-- Unified Service Scheduler - baseline schema (PostgreSQL 16)
-- Half-open intervals [start_at, end_at); overlap checks run in the booking transaction.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE dealership (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name       text NOT NULL,
    timezone   varchar(64) NOT NULL DEFAULT 'UTC'
);

CREATE TABLE dealership_opening_hours (
    dealership_id uuid NOT NULL REFERENCES dealership (id) ON DELETE RESTRICT,
    day_of_week   smallint NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    opens_at      time NOT NULL,
    closes_at     time NOT NULL,
    PRIMARY KEY (dealership_id, day_of_week),
    CONSTRAINT ck_opening_hours_window CHECK (closes_at > opens_at)
);

CREATE TABLE customer (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    external_id  varchar(64) UNIQUE,
    display_name text NOT NULL
);

CREATE TABLE vehicle (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id   uuid NOT NULL REFERENCES customer (id) ON DELETE RESTRICT,
    dealership_id uuid NOT NULL REFERENCES dealership (id) ON DELETE RESTRICT,
    vin           varchar(17) NOT NULL,
    CONSTRAINT uq_vehicle_dealership_vin UNIQUE (dealership_id, vin)
);

CREATE TABLE skill (
    id   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(64) NOT NULL UNIQUE
);

CREATE TABLE service_type (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    dealership_id    uuid NOT NULL REFERENCES dealership (id) ON DELETE RESTRICT,
    code             varchar(64) NOT NULL,
    duration_minutes integer NOT NULL CHECK (duration_minutes > 0 AND duration_minutes <= 1440),
    CONSTRAINT uq_service_type_dealership_code UNIQUE (dealership_id, code)
);

CREATE TABLE service_type_skill (
    service_type_id uuid NOT NULL REFERENCES service_type (id) ON DELETE RESTRICT,
    skill_id        uuid NOT NULL REFERENCES skill (id) ON DELETE RESTRICT,
    PRIMARY KEY (service_type_id, skill_id)
);

CREATE TABLE technician (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    dealership_id uuid NOT NULL REFERENCES dealership (id) ON DELETE RESTRICT,
    display_name  text NOT NULL
);

CREATE TABLE technician_skill (
    technician_id uuid NOT NULL REFERENCES technician (id) ON DELETE RESTRICT,
    skill_id      uuid NOT NULL REFERENCES skill (id) ON DELETE RESTRICT,
    PRIMARY KEY (technician_id, skill_id)
);

CREATE TABLE service_bay (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    dealership_id uuid NOT NULL REFERENCES dealership (id) ON DELETE RESTRICT,
    code          varchar(64) NOT NULL,
    CONSTRAINT uq_service_bay_dealership_code UNIQUE (dealership_id, code)
);

CREATE TABLE bay_service_type (
    service_bay_id  uuid NOT NULL REFERENCES service_bay (id) ON DELETE RESTRICT,
    service_type_id uuid NOT NULL REFERENCES service_type (id) ON DELETE RESTRICT,
    PRIMARY KEY (service_bay_id, service_type_id)
);

CREATE TABLE appointment (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id     uuid NOT NULL REFERENCES customer (id) ON DELETE RESTRICT,
    vehicle_id      uuid NOT NULL REFERENCES vehicle (id) ON DELETE RESTRICT,
    dealership_id   uuid NOT NULL REFERENCES dealership (id) ON DELETE RESTRICT,
    service_type_id uuid NOT NULL REFERENCES service_type (id) ON DELETE RESTRICT,
    technician_id   uuid NOT NULL REFERENCES technician (id) ON DELETE RESTRICT,
    service_bay_id  uuid NOT NULL REFERENCES service_bay (id) ON DELETE RESTRICT,
    start_at        timestamptz NOT NULL,
    end_at          timestamptz NOT NULL,
    status          varchar(32) NOT NULL DEFAULT 'CONFIRMED'
                    CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    created_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_appointment_interval CHECK (end_at > start_at)
);

CREATE TABLE booking_idempotency (
    idempotency_key     varchar(128) PRIMARY KEY,
    request_fingerprint varchar(64) NOT NULL,
    appointment_id      uuid NOT NULL REFERENCES appointment (id) ON DELETE RESTRICT,
    response_body       jsonb NOT NULL,
    created_at          timestamptz NOT NULL DEFAULT now(),
    expires_at          timestamptz NOT NULL
);

-- Overlap probes: active appointments only.
CREATE INDEX idx_appointment_tech_confirmed
    ON appointment (technician_id, start_at, end_at)
    WHERE status = 'CONFIRMED';

CREATE INDEX idx_appointment_bay_confirmed
    ON appointment (service_bay_id, start_at, end_at)
    WHERE status = 'CONFIRMED';

-- Dealership-scoped resource lists.
CREATE INDEX idx_technician_dealership_id ON technician (dealership_id);
CREATE INDEX idx_service_bay_dealership_id ON service_bay (dealership_id);
CREATE INDEX idx_service_type_dealership_id ON service_type (dealership_id);

-- Skill and bay bridge lookups by the referenced side.
CREATE INDEX idx_technician_skill_skill_id ON technician_skill (skill_id);
CREATE INDEX idx_service_type_skill_skill_id ON service_type_skill (skill_id);
CREATE INDEX idx_bay_service_type_service_type_id ON bay_service_type (service_type_id);

-- Idempotency retention cleanup.
CREATE INDEX idx_booking_idempotency_expires_at ON booking_idempotency (expires_at);
