import { test, expect } from "@playwright/test";
import {
  apiFetch,
  bookPayload,
  expectProblemCode,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { DEMO } from "../support/demo-ids.js";
import { firstAvailableSlot } from "../support/slots.js";

test.describe("J5 — Safe retry with Idempotency-Key", () => {
  const runId = process.env.E2E_RUN_ID ?? `${Date.now()}`;
  const key = `e2e-j5-${runId}`;

  test("replay and reuse rejection", async () => {
    const startTime = await firstAvailableSlot("j5");
    const altTime = await firstAvailableSlot("j5", 1);
    const body = bookPayload(DEMO.vehicleAlex, startTime);

    let firstId: string;

    await test.step("step 1: first POST with key → 201", async () => {
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body,
        idempotencyKey: key,
      });
      await expectStatus(res, 201, "step 1 first");
      const json = await parseJson<{ id: string }>(res);
      firstId = json.id;
    });

    await test.step("step 2: same body + key → 201 same id", async () => {
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body,
        idempotencyKey: key,
      });
      await expectStatus(res, 201, "step 2 replay");
      const json = await parseJson<{ id: string }>(res);
      expect(json.id).toBe(firstId!);
    });

    await test.step("step 3: same key different startTime → 400 IDEMPOTENCY_KEY_REUSED", async () => {
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body: bookPayload(DEMO.vehicleAlex, altTime),
        idempotencyKey: key,
      });
      await expectProblemCode(res, 400, "IDEMPOTENCY_KEY_REUSED", "step 3 key reuse");
    });
  });
});