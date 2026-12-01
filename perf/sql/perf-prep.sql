-- Perf prep: clean load-test rows and seed a larger demo fleet for WM-A stress.
-- LOCAL COMPOSE ONLY: wipes demo-dealership appointments + all idempotency keys.
-- Requires PERF_PREP_ALLOW=1 via wrapper scripts.
-- Id namespace: technicians …440901+, bays …441001+ (up to 96 extra pairs).
-- Placeholder __EXTRA_PAIRS__ replaced by Invoke-PerfPrep.ps1 (default 24, docker perf 64).

BEGIN;

-- Demo dealership only (Keyloop seed UUID)
DELETE FROM booking_idempotency;
DELETE FROM appointment
WHERE dealership_id = '550e8400-e29b-41d4-a716-446655440010'::uuid;

DELETE FROM bay_service_type
WHERE service_bay_id >= '550e8400-e29b-41d4-a716-446655441001'::uuid
  AND service_bay_id <= '550e8400-e29b-41d4-a716-446655441099'::uuid;

DELETE FROM technician_skill
WHERE technician_id >= '550e8400-e29b-41d4-a716-446655440901'::uuid
  AND technician_id <= '550e8400-e29b-41d4-a716-446655440999'::uuid;

DELETE FROM service_bay
WHERE id >= '550e8400-e29b-41d4-a716-446655441001'::uuid
  AND id <= '550e8400-e29b-41d4-a716-446655441099'::uuid;

DELETE FROM technician
WHERE id >= '550e8400-e29b-41d4-a716-446655440901'::uuid
  AND id <= '550e8400-e29b-41d4-a716-446655440999'::uuid;

INSERT INTO technician (id, dealership_id, display_name)
SELECT
  ('550e8400-e29b-41d4-a716-44665544' || lpad((900 + n)::text, 4, '0'))::uuid,
  '550e8400-e29b-41d4-a716-446655440010'::uuid,
  'Perf Tech ' || lpad(n::text, 2, '0')
FROM generate_series(1, __EXTRA_PAIRS__) AS n;

INSERT INTO technician_skill (technician_id, skill_id)
SELECT
  ('550e8400-e29b-41d4-a716-44665544' || lpad((900 + n)::text, 4, '0'))::uuid,
  '550e8400-e29b-41d4-a716-446655440071'::uuid
FROM generate_series(1, __EXTRA_PAIRS__) AS n;

INSERT INTO service_bay (id, dealership_id, code)
SELECT
  ('550e8400-e29b-41d4-a716-44665544' || lpad((1000 + n)::text, 4, '0'))::uuid,
  '550e8400-e29b-41d4-a716-446655440010'::uuid,
  'PERF-BAY-' || lpad(n::text, 2, '0')
FROM generate_series(1, __EXTRA_PAIRS__) AS n;

INSERT INTO bay_service_type (service_bay_id, service_type_id)
SELECT
  ('550e8400-e29b-41d4-a716-44665544' || lpad((1000 + n)::text, 4, '0'))::uuid,
  st.id
FROM generate_series(1, __EXTRA_PAIRS__) AS n
CROSS JOIN (
  SELECT id FROM service_type
  WHERE dealership_id = '550e8400-e29b-41d4-a716-446655440010'::uuid
) AS st;

COMMIT;

SELECT
  (SELECT count(*) FROM appointment WHERE dealership_id = '550e8400-e29b-41d4-a716-446655440010'::uuid) AS demo_appointments_after,
  (SELECT count(*) FROM technician WHERE dealership_id = '550e8400-e29b-41d4-a716-446655440010'::uuid) AS technicians,
  (SELECT count(*) FROM service_bay WHERE dealership_id = '550e8400-e29b-41d4-a716-446655440010'::uuid) AS bays;