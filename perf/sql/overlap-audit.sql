-- Overlap audit (FR-009 / SC-006). Expect zero rows from both queries.
-- Matches AppointmentRepository overlap logic: extends each booking end by turnover minutes.
-- psql -v turnover_minutes=N (default 0; must match scheduling.turnover-minutes on the API).

\if :{?turnover_minutes}
\else
\set turnover_minutes 0
\endif

\echo 'Technician overlap check (turnover_minutes=' :turnover_minutes ')'
SELECT a.id, b.id, a.technician_id, a.start_at, a.end_at, b.start_at, b.end_at
FROM appointment a
JOIN appointment b ON a.technician_id = b.technician_id
  AND a.id < b.id
  AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
  AND a.start_at < b.end_at + make_interval(mins => :'turnover_minutes'::integer)
  AND b.start_at < a.end_at + make_interval(mins => :'turnover_minutes'::integer);

\echo 'Service bay overlap check'
SELECT a.id, b.id, a.service_bay_id, a.start_at, a.end_at, b.start_at, b.end_at
FROM appointment a
JOIN appointment b ON a.service_bay_id = b.service_bay_id
  AND a.id < b.id
  AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
  AND a.start_at < b.end_at + make_interval(mins => :'turnover_minutes'::integer)
  AND b.start_at < a.end_at + make_interval(mins => :'turnover_minutes'::integer);