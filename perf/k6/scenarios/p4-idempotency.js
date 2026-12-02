/**
 * P4 / WM-C — parallel POSTs with same body and Idempotency-Key; expect all 201, one appointment id.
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
import { writeScenarioSummary } from '../lib/summary-export.js';

const PARALLEL = defaultVus();

export const options = {
  scenarios: {
    idempotency_storm: {
      executor: 'per-vu-iterations',
      vus: 1,
      iterations: 1,
      maxDuration: '2m',
    },
  },
  thresholds: {
    checks: ['rate==1'],
    http_req_failed: ['rate==0'],
  },
};

export function setup() {
  if (!healthCheck()) {
    throw new Error(`API not healthy at ${BASE_URL}; start docker compose and bootRun first.`);
  }
  const rid = runId();
  const startTime = uniqueStartTime(rid, 400);
  const body = autoAssignBody(
    DEMO.vehicle,
    DEMO.serviceTypeOil,
    DEMO.dealership,
    startTime,
  );
  return {
    body,
    idempotencyKey: `k6-p4-${rid}`,
    parallel: PARALLEL,
    startTime,
    runId: rid,
  };
}

export default function (data) {
  const requests = [];
  for (let i = 0; i < data.parallel; i++) {
    requests.push({
      method: 'POST',
      url: `${BASE_URL}${BOOKING_PATH}`,
      body: data.body,
      params: {
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': data.idempotencyKey,
        },
      },
    });
  }

  const responses = http.batch(requests);
  const ids = new Set();
  let status201 = 0;

  for (const res of responses) {
    check(res, { 'status is 201': (r) => r.status === 201 });
    if (res.status === 201) {
      status201 += 1;
      const id = appointmentId(res.body);
      if (id) {
        ids.add(id);
      }
    }
  }

  check(null, {
    'all responses 201': () => status201 === data.parallel,
    'single appointment id': () => ids.size === 1,
  });
}

export function handleSummary(data) {
  return writeScenarioSummary(data, {
    title: `P4 idempotency WM-C (parallel=${PARALLEL}) — AppointmentScheduler`,
    slug: 'p4-idempotency',
    stdoutLines: [
      `P4 idempotency (parallel=${PARALLEL}, run=${data.setup_data?.runId || 'n/a'})`,
      `  http_req_duration p95: ${data.metrics.http_req_duration?.values['p(95)']?.toFixed(2) ?? 'n/a'} ms`,
    ],
  });
}