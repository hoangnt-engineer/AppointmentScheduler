/**
 * P3 — moderate booking rate with unique start times per VU (no hot-slot contention).
 */

import http from 'k6/http';
import { check } from 'k6';
import {
  BASE_URL,
  BOOKING_PATH,
  DEMO,
  autoAssignBody,
  defaultVus,
  healthCheck,
  runId,
  uniqueStartTime,
} from '../config.js';
import { appointmentId } from '../lib/checks.js';

const VUS = Math.min(defaultVus(), 15);
const DURATION = __ENV.K6_DURATION || '2m';

export const options = {
  scenarios: {
    steady_book: {
      executor: 'constant-vus',
      vus: VUS,
      duration: DURATION,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.05'],
    checks: ['rate>0.95'],
  },
};

export function setup() {
  if (!healthCheck()) {
    throw new Error(`API not healthy at ${BASE_URL}`);
  }
  return { runId: runId() };
}

export default function (data) {
  const slotIndex = data.runId.length + __VU * 997 + __ITER * 13;
  const startTime = uniqueStartTime(data.runId, slotIndex);
  const vehicle = __VU % 2 === 1 ? DEMO.vehicle : DEMO.vehicle2;
  const body = autoAssignBody(
    vehicle,
    DEMO.serviceTypeOil,
    DEMO.dealership,
    startTime,
  );

  const res = http.post(`${BASE_URL}${BOOKING_PATH}`, body, {
    headers: { 'Content-Type': 'application/json' },
  });

  check(res, {
    '201 created': (r) => r.status === 201 && appointmentId(r.body) !== null,
  });
}