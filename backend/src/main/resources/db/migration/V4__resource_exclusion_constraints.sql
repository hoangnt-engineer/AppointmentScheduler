-- Defense in depth (production schedulers): DB rejects overlapping CONFIRMED intervals per resource.
CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE appointment
    ADD CONSTRAINT appointment_no_technician_overlap
    EXCLUDE USING gist (
        technician_id WITH =,
        tstzrange(start_at, end_at, '[)') WITH &&
    )
    WHERE (status = 'CONFIRMED');

ALTER TABLE appointment
    ADD CONSTRAINT appointment_no_service_bay_overlap
    EXCLUDE USING gist (
        service_bay_id WITH =,
        tstzrange(start_at, end_at, '[)') WITH &&
    )
    WHERE (status = 'CONFIRMED');
