-- Exit non-zero when any CONFIRMED technician or bay overlap exists (pipe-friendly; turnover=0).
DO $audit$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM appointment a
    JOIN appointment b ON a.technician_id = b.technician_id
      AND a.id < b.id
      AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
      AND a.start_at < b.end_at
      AND b.start_at < a.end_at
    LIMIT 1
  ) THEN
    RAISE EXCEPTION 'technician overlap detected';
  END IF;

  IF EXISTS (
    SELECT 1
    FROM appointment a
    JOIN appointment b ON a.service_bay_id = b.service_bay_id
      AND a.id < b.id
      AND a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
      AND a.start_at < b.end_at
      AND b.start_at < a.end_at
    LIMIT 1
  ) THEN
    RAISE EXCEPTION 'service bay overlap detected';
  END IF;
END $audit$;

\echo 'overlap audit OK (0 rows)'