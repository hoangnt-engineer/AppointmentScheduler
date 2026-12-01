/**
 * P1 / WM-D slice — sustained GET availability range (7-day window).
 */

import http from 'k6/http';
import { check } from 'k6';
import {
  BASE_URL,
  DEMO,
  availabilityRangePath,
  defaultVus,
  healthCheck,
  runId,
  uniqueStartTime,
} from '../config.js';

const VUS = Math.min(defaultVus(), 20);

export const options = {
  scenarios: {
    availability_read: {
      executor: 'constant-vus',
      vus: VUS,
      duration: '2m',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
  },
};

export function setup() {
  if (!healthCheck()) {
    throw new Error(`API not healthy at ${BASE_URL}`);
  }
  const rid = runId();
  const anchor = uniqueStartTime(rid, 50);
  const from = anchor;
  const toDate = new Date(anchor);
  toDate.setUTCDate(toDate.getUTCDate() + 7);
  const to = toDate.toISOString().replace('.000Z', 'Z');
  return { from, to, serviceTypeId: DEMO.serviceTypeOil, dealershipId: DEMO.dealership };
}

export default function (data) {
  const path = availabilityRangePath(data.dealershipId);
  const url = `${BASE_URL}${path}?serviceTypeId=${data.serviceTypeId}&from=${encodeURIComponent(data.from)}&to=${encodeURIComponent(data.to)}`;
  const res = http.get(url);
  check(res, {
    'status 200': (r) => r.status === 200,
  });
}