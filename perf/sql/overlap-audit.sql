-- Overlap audit (FR-009 / SC-006). Expect zero rows from both queries.
-- Technician overlaps among CONFIRMED (half-open [start, end))

\echo 'Technician overlap check'
SELECT a.id, b.id, a.technician_id, a.start_at, a.end_at, b.start_at, b.end_at
FROM appointment a
JOIN appointment b ON a.technician_id = b.technician_id
  AND a.id < b.id
  AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
  AND a.start_at < b.end_at AND b.start_at < a.end_at;

\echo 'Service bay overlap check'
SELECT a.id, b.id, a.service_bay_id, a.start_at, a.end_at, b.start_at, b.end_at
FROM appointment a
JOIN appointment b ON a.service_bay_id = b.service_bay_id
  AND a.id < b.id
  AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
  AND a.start_at < b.end_at AND b.start_at < a.end_at;