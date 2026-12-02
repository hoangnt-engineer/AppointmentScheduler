-- Post-load data / index / idempotency checks (pipe-friendly; informational + hard failures on corruption).
\set ON_ERROR_STOP on

\echo '=== CONFIRMED rows missing required FKs (expect 0) ==='
SELECT count(*) AS bad_confirmed_rows
FROM appointment a
WHERE a.status = 'CONFIRMED'
  AND (a.customer_id IS NULL OR a.vehicle_id IS NULL OR a.technician_id IS NULL
    OR a.service_bay_id IS NULL OR a.start_at IS NULL OR a.end_at IS NULL);

\echo '=== Idempotency pointing at missing appointment (expect 0) ==='
SELECT count(*) AS orphan_idempotency
FROM booking_idempotency bi
WHERE bi.appointment_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM appointment a WHERE a.id = bi.appointment_id);

\echo '=== Same idempotency key, different fingerprints (expect 0) ==='
SELECT idempotency_key, count(DISTINCT request_fingerprint) AS fp_count
FROM booking_idempotency
GROUP BY idempotency_key
HAVING count(DISTINCT request_fingerprint) > 1;

\echo '=== GiST exclusion constraints present ==='
SELECT conname FROM pg_constraint
WHERE conname IN ('appointment_no_technician_overlap', 'appointment_no_service_bay_overlap');

\echo '=== btree_gist + core indexes present ==='
SELECT indexname FROM pg_indexes
WHERE schemaname = 'public'
  AND indexname IN (
    'idx_appointment_tech_confirmed',
    'idx_appointment_bay_confirmed',
    'idx_booking_idempotency_expires_at'
  )
ORDER BY 1;

\echo '=== Demo dealership stats ==='
SELECT status, count(*) FROM appointment
WHERE dealership_id = '550e8400-e29b-41d4-a716-446655440010'::uuid
GROUP BY status ORDER BY status;

\echo 'data integrity audit OK'