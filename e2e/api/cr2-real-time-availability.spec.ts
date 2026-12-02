import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  availabilityCheckPath,
  availabilityRangePath,
  bookPayload,
  expectProblemCode,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { bookForJourney } from "../support/journey-booking.js";
import { firstAvailableSlot, rangeWindow } from "../support/slots.js";

/** Core requirement 2 — real-time availability for full service duration. */
test.describe("CR2 — Real-time availability check", () => {
  test("main: range slots include pair and full interval", async () => {
    const start = await firstAvailableSlot("cr2-range");
    const { from, to } = rangeWindow(start);
    const res = await apiFetch(availabilityRangePath(DEMO.serviceTypeOil, from, to));
    await expectStatus(res, 200, "CR2 range");
    const data = await parseJson<{
      slots?: { startTime: string; endTime: string; technicianId: string; serviceBayId: string }[];
    }>(res);
    const slot = data.slots?.find((s) => s.startTime === start);
    expect(slot).toBeTruthy();
    const startMs = Date.parse(slot!.startTime);
    const endMs = Date.parse(slot!.endTime);
    expect(endMs - startMs).toBe(60 * 60 * 1000);
    expect(slot!.technicianId).toBeTruthy();
    expect(slot!.serviceBayId).toBeTruthy();
  });

  test("main: check mirrors bookable pair for start", async () => {
    const start = await firstAvailableSlot("cr2-check");
    const res = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, start));
    const data = await parseJson<{ bookable: boolean; endTime?: string }>(res);
    expect(data.bookable).toBe(true);
    const durationMs = Date.parse(data.endTime!) - Date.parse(start);
    expect(durationMs).toBe(60 * 60 * 1000);
  });

  test("edge F1-7: from after to → 400", async () => {
    const res = await apiFetch(
      availabilityRangePath(DEMO.serviceTypeOil, "2035-08-10T12:00:00Z", "2035-08-10T08:00:00Z")
    );
    await expectProblemCode(res, 400, "VALIDATION_ERROR", "CR2 from after to");
  });

  test("edge skill-gated: diesel check false when qualified tech busy", async () => {
    const slot = await firstAvailableSlot("cr2-diesel-busy", 0, DEMO.serviceTypeDiesel);
    const book = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: bookPayload(DEMO.vehicleAlex, slot, DEMO.serviceTypeDiesel),
    });
    await expectStatus(book, 201, "CR2 block diesel tech");

    const check = await apiFetch(availabilityCheckPath(DEMO.serviceTypeDiesel, slot));
    const data = await parseJson<{ bookable: boolean }>(check);
    expect(data.bookable).toBe(false);
  });

  test("conflict F1-9: after cancel, slot bookable again", async ({}, testInfo) => {
    testInfo.skip(
      process.env.E2E_KEYCLOAK !== "1",
      "cancel requires JWT (E2E_KEYCLOAK=1)"
    );
    const { ownerTokenForVehicle } = await import("../support/owner-token.js");
    const { DEMO } = await import("../support/demo-ids.js");
    const token = await ownerTokenForVehicle(DEMO.vehicleAlex);
    const { startTime, body } = await bookForJourney("cr2-after-cancel");
    const id = String(body.id);
    await apiFetch(`/api/v1/appointments/${id}/cancel`, { method: "POST", token });

    const check = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, startTime));
    const data = await parseJson<{ bookable: boolean }>(check);
    expect(data.bookable).toBe(true);
  });
});