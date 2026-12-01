import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  bookAppointment,
  expectProblemCode,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { firstAvailableSlot } from "../support/slots.js";

test.describe("J8 — Reschedule moves job", () => {
  test("book T1 → T2 → conflict on T1", async () => {
    const t1 = await firstAvailableSlot("j8", 0);
    let t2 = await firstAvailableSlot("j8", 1);
    if (t2 === t1) {
      t2 = await firstAvailableSlot("j8", 2);
    }
    let appointmentId: string;

    await test.step("step 1: book at T1", async () => {
      const { status, body } = await bookAppointment(t1, DEMO.vehicleAlex);
      expect(status).toBe(201);
      appointmentId = String(body.id);
    });

    await test.step("step 2: reschedule to free T2", async () => {
      const res = await apiFetch(`/api/v1/appointments/${appointmentId}/reschedule`, {
        method: "POST",
        body: { startTime: t2 },
      });
      await expectStatus(res, 200, "step 2 reschedule");
      const body = await parseJson<{ startTime: string }>(res);
      expect(body.startTime).toBe(t2);
    });

    await test.step("setup: hold T1 with another booking", async () => {
      const { status } = await bookAppointment(t1, DEMO.vehicleBlair);
      expect(status).toBe(201);
    });

    await test.step("step 3: reschedule into held T1 → 409", async () => {
      const res = await apiFetch(`/api/v1/appointments/${appointmentId}/reschedule`, {
        method: "POST",
        body: {
          startTime: t1,
          technicianId: DEMO.technician1,
          serviceBayId: DEMO.bay1,
        },
      });
      await expectProblemCode(res, 409, "BOOKING_CONFLICT", "step 3 conflict");
    });

    await test.step("appointment still at T2", async () => {
      const res = await apiFetch(`/api/v1/appointments/${appointmentId}`);
      const body = await parseJson<{ startTime: string }>(res);
      expect(body.startTime).toBe(t2);
    });
  });
});