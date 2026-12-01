/**
 * P2 / WM-B — hot-slot storm: N concurrent POSTs, same startTime, expect 1×201 and (N-1)×409.
 */

import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import {
  BASE_URL,
  BOOKING_PATH,
  DEMO,
  explicitPairBody,
  defaultVus,
  healthCheck,
  runId,
  uniqueStartTime,
} from '../config.js';
import { isBookingConflict, appointmentId } from '../lib/checks.js';
import { htmlReport } from '../lib/html-report.js';

http.setResponseCallback(http.expectedStatuses(201, 409));

const VUS = defaultVus();

const booking201 = new Counter('booking_201');
const booking409 = new Counter('booking_409');

export const options = {
  scenarios: {
    hot_slot: {
      executor: 'shared-iterations',
      vus: VUS,
      iterations: VUS,
      maxDuration: '3m',
    },
  },
  thresholds: {
    booking_201: ['count==1'],
    booking_409: [`count==${VUS - 1}`],
    checks: ['rate==1'],
  },
};

export function setup() {
  if (!healthCheck()) {
    throw new Error(`API not healthy at ${BASE_URL}; start docker compose and bootRun first.`);
  }
  const rid = runId();
  return {
    startTime: uniqueStartTime(rid, 2),
    vus: VUS,
    runId: rid,
  };
}

export default function (data) {
  const vehicle = __VU % 2 === 1 ? DEMO.vehicle : DEMO.vehicle2;
  const body = explicitPairBody(
    vehicle,
    DEMO.serviceTypeOil,
    DEMO.dealership,
    data.startTime,
    DEMO.technician1,
    DEMO.bay1,
  );

  const res = http.post(`${BASE_URL}${BOOKING_PATH}`, body, {
    headers: { 'Content-Type': 'application/json' },
  });

  if (res.status === 201) {
    booking201.add(1);
    check(res, {
      '201 has appointment id': (r) => appointmentId(r.body) !== null,
    });
    return;
  }

  if (res.status === 409) {
    booking409.add(1);
    check(res, {
      '409 BOOKING_CONFLICT': (r) => isBookingConflict(r),
    });
    return;
  }

  check(res, { 'unexpected status': () => false });
}

export function handleSummary(data) {
  const text = [
    `P2 hot-slot (vus=${VUS}, run=${data.setup_data?.runId || 'n/a'})`,
    `  booking_201: ${data.metrics.booking_201?.values.count ?? 0} (expect 1)`,
    `  booking_409: ${data.metrics.booking_409?.values.count ?? 0} (expect ${VUS - 1})`,
    `  http_req_duration p95: ${data.metrics.http_req_duration?.values['p(95)']?.toFixed(2) ?? 'n/a'} ms`,
    '',
    'Run overlap audit: perf/scripts/run-p2.ps1 or docs/perf-run.md',
  ].join('\n');
  const stamp = __ENV.PERF_REPORT_STAMP || 'latest';
  const htmlPath = `perf/reports/${stamp}-p2-hot-slot.html`;
  const jsonPath = `perf/reports/${stamp}-p2-hot-slot.json`;
  return {
    stdout: text,
    [jsonPath]: JSON.stringify(data, null, 2),
    [htmlPath]: htmlReport(data, `P2 hot-slot (VUs=${VUS})`, [
      `Expected booking_201=1, booking_409=${VUS - 1}`,
    ]),
  };
}