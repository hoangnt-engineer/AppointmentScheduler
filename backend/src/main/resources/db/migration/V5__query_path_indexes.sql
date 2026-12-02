-- Read-path indexes aligned with AppointmentRepository list + availability window queries.
-- Safe additive change; no data migration.

CREATE INDEX idx_appointment_customer_start
    ON appointment (customer_id, start_at);

CREATE INDEX idx_appointment_dealership_confirmed_start
    ON appointment (dealership_id, start_at, end_at)
    WHERE status = 'CONFIRMED';