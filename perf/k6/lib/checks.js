/**
 * Response helpers for booking perf scenarios.
 */

export function parseJsonSafe(body) {
  try {
    return JSON.parse(body);
  } catch {
    return null;
  }
}

export function problemCode(body) {
  const j = typeof body === 'string' ? parseJsonSafe(body) : body;
  if (!j) {
    return null;
  }
  return j.code || j.title || null;
}

export function appointmentId(body) {
  const j = typeof body === 'string' ? parseJsonSafe(body) : body;
  if (!j || !j.id) {
    return null;
  }
  return String(j.id);
}

export function isBookingConflict(res) {
  if (res.status !== 409) {
    return false;
  }
  return problemCode(res.body) === 'BOOKING_CONFLICT';
}