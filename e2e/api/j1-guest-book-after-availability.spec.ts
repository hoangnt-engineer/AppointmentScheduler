import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  availabilityCheckPath,
  availabilityRangePath,
  bookAppointment,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { firstAvailableSlot, rangeWindow } from "../support/slots.js";

test.describe("J1 — Guest books after checking availability", () => {
  test("F0 → F1 → F2-A happy path", async () => {
    const startTime = await firstAvailableSlot("j1");
    await test.step("step 1: dealership service catalog", async () => {
      const dealer = await apiFetch(`/api/v1/dealerships/${DEMO.dealershipId}`);
      await expectStatus(dealer, 200, "step 1 dealership");
      const types = await apiFetch(`/api/v1/dealerships/${DEMO.dealershipId}/service-types`);
      await expectStatus(types, 200, "step 1 service types");
      const catalog = await parseJson<{ serviceTypes?: { id: string }[] }>(types);
      expect(catalog.serviceTypes?.some((t) => t.id === DEMO.serviceTypeOil)).toBeTruthy();
    });

    const { from, to } = rangeWindow(startTime);

    await test.step("step 2: 7-day availability range", async () => {
      const res = await apiFetch(availabilityRangePath(DEMO.serviceTypeOil, from, to));
      await expectStatus(res, 200, "step 2 range");
      const data = await parseJson<{ slots?: unknown[] }>(res);
      expect((data.slots?.length ?? 0) > 0).toBeTruthy();
    });

    let bookedTechnicianId: string;
    let bookedBayId: string;

    await test.step("step 3: point check bookable", async () => {
      const res = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, startTime));
      await expectStatus(res, 200, "step 3 check");
      const data = await parseJson<{
        bookable: boolean;
        technicianId?: string;
        serviceBayId?: string;
      }>(res);
      expect(data.bookable).toBe(true);
      bookedTechnicianId = String(data.technicianId);
      bookedBayId = String(data.serviceBayId);
    });

    let appointmentId: string;

    await test.step("step 4: POST book auto-assign", async () => {
      const { status, body } = await bookAppointment(startTime);
      expect(status).toBe(201);
      expect(body.customerId).toBe(DEMO.customerAlex);
      expect(body.vehicleId).toBe(DEMO.vehicleAlex);
      expect(body.technicianId).toBeTruthy();
      expect(body.serviceBayId).toBeTruthy();
      appointmentId = String(body.id);
    });

    await test.step("step 5: same pair at start → 409", async () => {
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body: {
          vehicleId: DEMO.vehicleBlair,
          serviceTypeId: DEMO.serviceTypeOil,
          dealershipId: DEMO.dealershipId,
          startTime,
          technicianId: bookedTechnicianId,
          serviceBayId: bookedBayId,
        },
      });
      expect(res.status).toBe(409);
    });

    expect(appointmentId!).toBeTruthy();
  });
});