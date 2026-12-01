import { createHash } from "node:crypto";
import { DEMO } from "./demo-ids.js";
import {
  apiFetch,
  availabilityCheckPath,
  availabilityRangePath,
  parseJson,
} from "./api-client.js";

export type ApiSlot = {
  startTime: string;
  endTime: string;
  technicianId: string;
  serviceBayId: string;
};

function hashSpread(journeyKey: string, salt: number): number {
  const run = process.env.E2E_RUN_ID ?? String(process.pid);
  const worker = process.env.PLAYWRIGHT_WORKER_INDEX ?? "0";
  const digest = createHash("sha256").update(`${journeyKey}:${worker}:${run}:${salt}`).digest();
  return (digest[0]! + digest[1]! * 256) % 180;
}

/** Future UTC slot on a weekday (shop hours seed). Spread by journey + worker + run. */
export function journeySlot(journeyKey: string, hourOffset = 0): string {
  const dayOffset = hashSpread(journeyKey, hourOffset);
  const hour = 10 + (hourOffset % 4);
  const minute = hashSpread(journeyKey, hourOffset + 99) % 40;
  const base = new Date(Date.UTC(2035, 5, 3 + dayOffset, hour, minute, 0));
  while (base.getUTCDay() === 0 || base.getUTCDay() === 6) {
    base.setUTCDate(base.getUTCDate() + 1);
  }
  return base.toISOString().replace(/\.\d{3}Z$/, "Z");
}

export const WIDE_RANGE_FROM = "2035-01-01T00:00:00Z";
export const WIDE_RANGE_TO = "2035-03-15T00:00:00Z";

export function rangeWindow(startSlot: string, days = 7): { from: string; to: string } {
  const start = new Date(startSlot);
  const end = new Date(start);
  end.setUTCDate(end.getUTCDate() + days);
  return { from: startSlot, to: end.toISOString().replace(/\.\d{3}Z$/, "Z") };
}

/** Pick a free slot from API when fixed instants are exhausted (polluted DB). */
export async function firstAvailableSlot(
  journeyKey: string,
  hourOffset = 0,
  serviceTypeId: string = DEMO.serviceTypeOil
): Promise<string> {
  const from = journeySlot(journeyKey, hourOffset);
  const end = new Date(from);
  end.setUTCDate(end.getUTCDate() + 21);
  const to = end.toISOString().replace(/\.\d{3}Z$/, "Z");
  const res = await apiFetch(availabilityRangePath(serviceTypeId, from, to));
  const data = await parseJson<{ slots?: { startTime: string }[] }>(res);
  const slots = data.slots ?? [];
  if (!slots.length) {
    throw new Error(`no bookable slots from ${from} (${journeyKey})`);
  }
  const idx = hashSpread(journeyKey, hourOffset) % slots.length;
  return slots[idx]!.startTime;
}

async function loadRangeSlots(
  journeyKey: string,
  serviceTypeId: string = DEMO.serviceTypeOil
): Promise<ApiSlot[]> {
  const from = journeySlot(journeyKey, 0);
  const end = new Date(from);
  end.setUTCDate(end.getUTCDate() + 21);
  const to = end.toISOString().replace(/\.\d{3}Z$/, "Z");
  const res = await apiFetch(availabilityRangePath(serviceTypeId, from, to));
  const data = await parseJson<{ slots?: ApiSlot[] }>(res);
  return data.slots ?? [];
}

/** Two consecutive range slots with same tech+bay (F2-14). */
export async function findBackToBackPair(journeyKey: string): Promise<{
  first: ApiSlot;
  secondStart: string;
}> {
  const slots = await loadRangeSlots(journeyKey);
  for (const slot of slots) {
    const next = slots.find(
      (candidate) =>
        candidate.startTime === slot.endTime &&
        candidate.technicianId === slot.technicianId &&
        candidate.serviceBayId === slot.serviceBayId
    );
    if (next) {
      return { first: slot, secondStart: next.startTime };
    }
  }
  throw new Error(`no back-to-back pair in range (${journeyKey})`);
}

/** Start time where check says bookable; used before explicit-pair books. */
export async function findVerifiedBookableStart(journeyKey: string): Promise<{
  startTime: string;
  technicianId: string;
  serviceBayId: string;
}> {
  const slots = await loadRangeSlots(journeyKey);
  const start = hashSpread(journeyKey, 0) % Math.max(slots.length, 1);
  for (let i = 0; i < slots.length; i++) {
    const slot = slots[(start + i) % slots.length]!;
    const check = await apiFetch(
      availabilityCheckPath(DEMO.serviceTypeOil, slot.startTime)
    );
    const data = await parseJson<{
      bookable: boolean;
      technicianId?: string;
      serviceBayId?: string;
    }>(check);
    if (
      data.bookable &&
      data.technicianId === slot.technicianId &&
      data.serviceBayId === slot.serviceBayId
    ) {
      return {
        startTime: slot.startTime,
        technicianId: slot.technicianId,
        serviceBayId: slot.serviceBayId,
      };
    }
  }
  throw new Error(`no verified bookable start (${journeyKey})`);
}