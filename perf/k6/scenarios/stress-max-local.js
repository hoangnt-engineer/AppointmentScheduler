/**
 * Real-traffic mix (WM-A): reads + auto-assign POSTs on unique slots (random pair spread).
 * Optional light same-start burst to sample 409 rate without pinning one pair.
 */

import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend, Rate } from 'k6/metrics';
import {
  BASE_URL,
  BOOKING_PATH,
  DEMO,
  autoAssignBody,
  availabilityRangePath,
  healthCheck,
  maxVus,
  peakBookRps,
  runId,
  uniqueStartTime,
} from '../config.js';
import { appointmentId, isAcceptableBookRejection } from '../lib/checks.js';
import { htmlReport } from '../lib/html-report.js';

http.setResponseCallback(http.expectedStatuses(200, 201, 400, 409, 503));

const MAX_VUS = maxVus();
const PEAK_RPS = peakBookRps();
// K6_DURATION env overrides entire scenario in k6 v2+; use K6_STRESS_HOLD instead.
const DURATION = __ENV.K6_STRESS_HOLD || '90s';
const CEILING_PROBE =
  __ENV.K6_CEILING_PROBE === '1' || String(__ENV.K6_CEILING_PROBE).toLowerCase() === 'true';

const booking201 = new Counter('booking_201');
const booking409 = new Counter('booking_409');
const booking400 = new Counter('booking_400');
const readOk = new Counter('read_range_ok');
const bookLatency = new Trend('book_latency', true);
const readLatency = new Trend('read_range_latency', true);
const realisticMix = new Rate('realistic_mix_ok');

export const options = {
  scenarios: {
    realistic_traffic: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '20s', target: Math.min(30, MAX_VUS) },
        { duration: '30s', target: Math.min(60, MAX_VUS) },
        { duration: DURATION, target: MAX_VUS },
        { duration: '15s', target: 0 },
      ],
      gracefulRampDown: '15s',
    },
  },
  thresholds: CEILING_PROBE
    ? {}
    : {
        realistic_mix_ok: ['rate>0.95'],
        http_req_failed: ['rate<0.05'],
        booking_201: ['count>10'],
      },
};

export function setup() {
  if (!healthCheck()) {
    throw new Error(`API not healthy at ${BASE_URL}; start docker compose and bootRun first.`);
  }
  const rid = runId();
  const anchor = uniqueStartTime(rid, 100);
  const toDate = new Date(anchor);
  toDate.setUTCDate(toDate.getUTCDate() + 7);
  const sharedPeek = uniqueStartTime(rid, 500);
  return {
    runId: rid,
    rangeFrom: anchor,
    rangeTo: toDate.toISOString().replace('.000Z', 'Z'),
    sharedPeek,
  };
}

export default function (data) {
  const roll = Math.random();
  if (roll < 0.7) {
    readRange(data);
    return;
  }
  if (roll < 0.95) {
    bookUniqueSlot(data);
    return;
  }
  checkThenMaybeBook(data);
}

function readRange(data) {
  const path = availabilityRangePath(DEMO.dealership);
  const url = `${BASE_URL}${path}?serviceTypeId=${DEMO.serviceTypeOil}&from=${encodeURIComponent(data.rangeFrom)}&to=${encodeURIComponent(data.rangeTo)}`;
  const res = http.get(url, { tags: { kind: 'read' } });
  readLatency.add(res.timings.duration);
  const ok = check(res, { 'range 200': (r) => r.status === 200 });
  realisticMix.add(ok);
  if (ok) {
    readOk.add(1);
  }
}

function bookUniqueSlot(data) {
  const slotIndex = data.runId.length + __VU * 991 + __ITER * 17;
  const startTime = uniqueStartTime(data.runId, slotIndex);
  const vehicle = __ITER % 2 === 0 ? DEMO.vehicle : DEMO.vehicle2;
  const body = autoAssignBody(vehicle, DEMO.serviceTypeOil, DEMO.dealership, startTime);
  const res = http.post(`${BASE_URL}${BOOKING_PATH}`, body, {
    headers: { 'Content-Type': 'application/json' },
    tags: { kind: 'book_unique' },
  });
  bookLatency.add(res.timings.duration);
  recordBook(res, true);
}

function checkThenMaybeBook(data) {
  const url = `${BASE_URL}/api/v1/dealerships/${DEMO.dealership}/availability/check?serviceTypeId=${DEMO.serviceTypeOil}&startTime=${encodeURIComponent(data.sharedPeek)}`;
  const checkRes = http.get(url, { tags: { kind: 'check' } });
  const ok = check(checkRes, { 'check 200': (r) => r.status === 200 });
  realisticMix.add(ok);
  let bookable = false;
  try {
    bookable = checkRes.json('bookable') === true;
  } catch {
    bookable = false;
  }
  if (!ok || !bookable) {
    return;
  }
  const vehicle = __VU % 2 === 0 ? DEMO.vehicle : DEMO.vehicle2;
  const body = autoAssignBody(vehicle, DEMO.serviceTypeOil, DEMO.dealership, data.sharedPeek);
  const res = http.post(`${BASE_URL}${BOOKING_PATH}`, body, {
    headers: { 'Content-Type': 'application/json' },
    tags: { kind: 'book_peek' },
  });
  bookLatency.add(res.timings.duration);
  recordBook(res, true);
  sleep(0.05);
}

function recordBook(res, trackMix) {
  if (res.status === 201) {
    booking201.add(1);
    if (trackMix) {
      realisticMix.add(check(res, { '201 id': (r) => appointmentId(r.body) !== null }));
    }
    return;
  }
  if (res.status === 409) {
    booking409.add(1);
    if (trackMix) {
      realisticMix.add(check(res, { '409 rejected': (r) => isAcceptableBookRejection(r) }));
    }
    return;
  }
  if (res.status === 400) {
    booking400.add(1);
    realisticMix.add(false);
    return;
  }
  realisticMix.add(false);
  check(res, { 'unexpected': () => false });
}

export function handleSummary(data) {
  const m = data.metrics;
  const text = [
    '=== stress-max-local (real traffic WM-A + random auto-assign) ===',
    `run=${data.setup_data?.runId || 'n/a'}`,
    '',
    'Mix ~70% GET range, ~25% POST unique slot (auto-assign), ~5% check→POST',
    '',
    `  booking 201: ${m.booking_201?.values.count ?? 0}`,
    `  booking 409: ${m.booking_409?.values.count ?? 0} (BOOKING_CONFLICT + RESOURCE_UNAVAILABLE)`,
    `  booking 400: ${m.booking_400?.values.count ?? 0}`,
    `  read range ok: ${m.read_range_ok?.values.count ?? 0}`,
    '',
    `  book p95 ms: ${fmt(m.book_latency?.values['p(95)'])}`,
    `  read p95 ms: ${fmt(m.read_range_latency?.values['p(95)'])}`,
    '',
    'Run overlap audit after sustained load.',
  ].join('\n');
  const stamp = __ENV.PERF_REPORT_STAMP || 'latest';
  const htmlPath = `perf/reports/${stamp}-stress-max.html`;
  const jsonPath = `perf/reports/${stamp}-stress-max.json`;
  return {
    stdout: text,
    [jsonPath]: JSON.stringify(data, null, 2),
    [htmlPath]: htmlReport(data, 'Stress-max WM-A mix', [
      'Fleet: run perf-prep before test (26 tech × 26 bay).',
    ]),
  };
}

function fmt(v) {
  return v === undefined || v === null ? 'n/a' : Number(v).toFixed(2);
}