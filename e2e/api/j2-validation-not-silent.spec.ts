import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  bookPayload,
  bookAppointment,
  expectProblemCode,
  expectStatus,
} from "../support/api-client.js";
import { firstAvailableSlot, journeySlot } from "../support/slots.js";

test.describe("J2 — Integrator sees validation, not silent failure", () => {
  test("validation and conflict errors", async () => {
    const heldSlot = await firstAvailableSlot("j2");
    await test.step("step 1: technician without bay → 400", async () => {
      const badSlot = await firstAvailableSlot("j2-val", 1);
      const body = {
        ...bookPayload(DEMO.vehicleAlex, badSlot),
        technicianId: DEMO.technician1,
      };
      const res = await apiFetch("/api/v1/appointments", { method: "POST", body });
      await expectStatus(res, 400, "step 1 validation");
    });

    let technicianId: string;
    let serviceBayId: string;

    await test.step("setup: hold slot for conflict", async () => {
      const { status, body } = await bookAppointment(heldSlot);
      expect(status).toBe(201);
      technicianId = String(body.technicianId);
      serviceBayId = String(body.serviceBayId);
    });

    await test.step("step 2: duplicate slot → 409 BOOKING_CONFLICT", async () => {
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body: {
          ...bookPayload(DEMO.vehicleBlair, heldSlot),
          technicianId,
          serviceBayId,
        },
      });
      await expectProblemCode(res, 409, "BOOKING_CONFLICT", "step 2 conflict");
    });
  });
});