import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  bookPayload,
  expectProblemCode,
  expectStatus,
  explicitBookPayload,
  parseJson,
} from "../support/api-client.js";
import { bookForJourney } from "../support/journey-booking.js";
import { firstAvailableSlot } from "../support/slots.js";

/** Core requirement 1 — resource-constrained booking (US1). */
test.describe("CR1 — Resource constrained booking", () => {
  test("main: valid request creates bookable commitment", async () => {
    const { status, body } = await bookForJourney("cr1-main");
    expect(status).toBe(201);
    expect(body.dealershipId).toBe(DEMO.dealershipId);
    expect(body.vehicleId).toBe(DEMO.vehicleAlex);
    expect(body.serviceTypeId).toBe(DEMO.serviceTypeOil);
    expect(body.technicianId).toBeTruthy();
    expect(body.serviceBayId).toBeTruthy();
  });

  test("edge F2-3: bay without technician → 400 VALIDATION_ERROR", async () => {
    const slot = await firstAvailableSlot("cr1-bay-only");
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: { ...bookPayload(DEMO.vehicleAlex, slot), serviceBayId: DEMO.bay1 },
    });
    await expectProblemCode(res, 400, "VALIDATION_ERROR", "CR1 bay only");
  });

  test("edge US1-4: vehicle not at dealership → 400", async () => {
    const slot = await firstAvailableSlot("cr1-wrong-dealer");
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: {
        ...explicitBookPayload(DEMO.vehicleAlex, slot, DEMO.technician1, DEMO.bay1),
        dealershipId: "550e8400-e29b-41d4-a716-446655440099",
      },
    });
    await expectProblemCode(res, 400, "VALIDATION_ERROR", "CR1 wrong dealer");
  });

  test("edge F2-1: unknown vehicleId → 400", async () => {
    const slot = await firstAvailableSlot("cr1-bad-vehicle");
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: bookPayload("550e8400-e29b-41d4-a716-446655449996", slot),
    });
    await expectProblemCode(res, 400, "VALIDATION_ERROR", "CR1 unknown vehicle");
  });

  test("edge US1-8: diesel on tech without skill → 400", async () => {
    const slot = await firstAvailableSlot("cr1-diesel-skill");
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(
        DEMO.vehicleAlex,
        slot,
        DEMO.technician1,
        DEMO.bay2,
        DEMO.serviceTypeDiesel
      ),
    });
    await expectProblemCode(res, 400, "VALIDATION_ERROR", "CR1 diesel skill");
  });

  test("main US1-6: skill-gated diesel auto-assign → 201", async () => {
    const slot = await firstAvailableSlot("cr1-diesel-ok", 0, DEMO.serviceTypeDiesel);
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: bookPayload(DEMO.vehicleAlex, slot, DEMO.serviceTypeDiesel),
    });
    await expectStatus(res, 201, "CR1 diesel book");
    const body = await parseJson<{ technicianId: string; serviceTypeId: string }>(res);
    expect(body.serviceTypeId).toBe(DEMO.serviceTypeDiesel);
    expect(body.technicianId).toBe(DEMO.technician2);
  });

  test("conflict F2-6: explicit pair already held → 409", async () => {
    const slot = await firstAvailableSlot("cr1-conflict");
    const firstRes = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: bookPayload(DEMO.vehicleAlex, slot),
    });
    await expectStatus(firstRes, 201, "CR1 hold slot");
    const first = await parseJson<{ technicianId: string; serviceBayId: string }>(firstRes);
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(
        DEMO.vehicleBlair,
        slot,
        String(first.technicianId),
        String(first.serviceBayId)
      ),
    });
    await expectProblemCode(res, 409, "BOOKING_CONFLICT", "CR1 pair busy");
  });
});