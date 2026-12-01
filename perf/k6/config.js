/**
 * Shared k6 config — demo UUIDs mirror backend DemoIds / V2__demo_seed.sql.
 */

import http from 'k6/http';

export const BASE_URL = __ENV.K6_BASE_URL || 'http://localhost:8080';

export const DEMO = {
  dealership: '550e8400-e29b-41d4-a716-446655440010',
  vehicle: '550e8400-e29b-41d4-a716-446655440031',
  vehicle2: '550e8400-e29b-41d4-a716-446655440032',
  serviceTypeOil: '550e8400-e29b-41d4-a716-446655440041',
  technician1: '550e8400-e29b-41d4-a716-446655440051',
  bay1: '550e8400-e29b-41d4-a716-446655440061',
};

export const BOOKING_PATH = '/api/v1/appointments';

export function runId() {
  const fromEnv = __ENV.RUN_ID;
  if (fromEnv) {
    return fromEnv;
  }
  return String(Date.now());
}

/**
 * Unique bookable slot (2035+, weekday, within demo hours).
 * Seed: Europe/London Mon–Fri 08:00–17:00 (V3__opening_hours.sql).
 * Use 09:00–15:00 UTC on weekdays to stay inside the window year-round.
 */
export function uniqueStartTime(runId, slotIndex = 0) {
  let offset = slotIndex;
  for (let i = 0; i < runId.length; i++) {
    offset += runId.charCodeAt(i);
  }
  const base = new Date('2035-06-03T09:00:00.000Z');
  const dayOffset = offset % 45;
  base.setUTCDate(base.getUTCDate() + dayOffset);
  while (base.getUTCDay() === 0 || base.getUTCDay() === 6) {
    base.setUTCDate(base.getUTCDate() + 1);
  }
  const minuteBump = (offset % 24) * 15;
  base.setUTCMinutes(base.getUTCMinutes() + minuteBump);
  if (base.getUTCHours() >= 16) {
    base.setUTCHours(10);
  }
  return base.toISOString().replace('.000Z', 'Z');
}

export function autoAssignBody(vehicleId, serviceTypeId, dealershipId, startTime) {
  return JSON.stringify({
    vehicleId,
    serviceTypeId,
    dealershipId,
    startTime,
  });
}

/** Same tech+bay for every caller — maximizes 409 storm on one hot slot (SC-006). */
export function explicitPairBody(
  vehicleId,
  serviceTypeId,
  dealershipId,
  startTime,
  technicianId,
  serviceBayId,
) {
  return JSON.stringify({
    vehicleId,
    serviceTypeId,
    dealershipId,
    startTime,
    technicianId,
    serviceBayId,
  });
}

export function availabilityRangePath(dealershipId) {
  return `/api/v1/dealerships/${dealershipId}/availability`;
}

export function defaultVus() {
  // Use K6_P2_VUS — built-in k6 also reads K6_VUS and overrides scenario config (k6 v2+).
  const n = parseInt(__ENV.K6_P2_VUS || '30', 10);
  return Number.isFinite(n) && n > 0 ? n : 30;
}

/** Upper bound for local stress (bottleneck / conflict demos). */
export function maxVus() {
  const n = parseInt(__ENV.K6_MAX_VUS || '100', 10);
  return Number.isFinite(n) && n > 0 ? n : 100;
}

export function peakBookRps() {
  const n = parseInt(__ENV.K6_PEAK_RPS || '50', 10);
  return Number.isFinite(n) && n > 0 ? n : 50;
}

export function healthCheck() {
  const res = http.get(`${BASE_URL}/actuator/health`);
  return res.status === 200;
}