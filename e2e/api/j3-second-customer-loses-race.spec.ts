import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  bookPayload,
  bookAppointment,
  availabilityCheckPath,
  expectProblemCode,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { firstAvailableSlot } from "../support/slots.js";

test.describe("J3 — Second customer loses race for same slot", () => {
  test("stale book after first 201", async () => {
    const slot = await firstAvailableSlot("j3");
    await test.step("step 1: slot bookable", async () => {
      const res = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, slot));
      await expectStatus(res, 200, "step 1 check");
      const data = await parseJson<{ bookable: boolean }>(res);
      expect(data.bookable).toBe(true);
    });

    let staleTechnicianId: string;
    let staleBayId: string;

    await test.step("step 1b: capture pair from check", async () => {
      const res = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, slot));
      const data = await parseJson<{ technicianId?: string; serviceBayId?: string }>(res);
      staleTechnicianId = String(data.technicianId);
      staleBayId = String(data.serviceBayId);
    });

    await test.step("step 2: client A books", async () => {
      const { status } = await bookAppointment(slot, DEMO.vehicleAlex);
      expect(status).toBe(201);
    });

    await test.step("step 3: client B stale explicit pair → 409", async () => {
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body: {
          ...bookPayload(DEMO.vehicleBlair, slot),
          technicianId: staleTechnicianId,
          serviceBayId: staleBayId,
        },
      });
      await expectProblemCode(res, 409, "BOOKING_CONFLICT", "step 3 race loser");
    });
  });
});