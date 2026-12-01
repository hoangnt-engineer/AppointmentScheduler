import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  availabilityRangePath,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { journeySlot, rangeWindow } from "../support/slots.js";

/** F0 happy path — quickstart scenario 10. */
test.describe("J11 — Discover dealership and catalog", () => {
  test("F0 → use catalog id in F1", async () => {
    let serviceTypeId: string;

    await test.step("step 1: GET dealership profile", async () => {
      const res = await apiFetch(`/api/v1/dealerships/${DEMO.dealershipId}`);
      await expectStatus(res, 200, "step 1 dealership");
      const body = await parseJson<{ name?: string; timeZone?: string }>(res);
      expect(body.name).toBeTruthy();
      expect(body.timeZone).toBe("Europe/London");
    });

    await test.step("step 2: GET service types", async () => {
      const res = await apiFetch(`/api/v1/dealerships/${DEMO.dealershipId}/service-types`);
      await expectStatus(res, 200, "step 2 catalog");
      const body = await parseJson<{ serviceTypes?: { id: string; durationMinutes?: number }[] }>(
        res
      );
      const oil = body.serviceTypes?.find((t) => t.id === DEMO.serviceTypeOil);
      expect(oil?.durationMinutes).toBe(60);
      serviceTypeId = oil!.id;
    });

    await test.step("step 3: availability with catalog serviceTypeId", async () => {
      const start = journeySlot("j11");
      const { from, to } = rangeWindow(start);
      const res = await apiFetch(availabilityRangePath(serviceTypeId, from, to));
      await expectStatus(res, 200, "step 3 availability");
      const data = await parseJson<{ slots?: unknown[] }>(res);
      expect((data.slots?.length ?? 0) > 0).toBeTruthy();
    });
  });

  test("F0-1 unknown dealership → 404 NOT_FOUND", async () => {
    const missing = "550e8400-e29b-41d4-a716-446655449998";
    const res = await apiFetch(`/api/v1/dealerships/${missing}`);
    await expectStatus(res, 404, "F0-1 unknown dealer");
    const body = await parseJson<{ code?: string }>(res);
    expect(body.code).toBe("NOT_FOUND");
  });
});