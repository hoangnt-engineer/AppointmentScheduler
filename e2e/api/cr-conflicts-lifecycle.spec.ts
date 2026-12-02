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
import { findBackToBackPair, findVerifiedBookableStart, firstAvailableSlot } from "../support/slots.js";

/** Conflict + lifecycle edges across F2 / F4 / F5. */
test.describe("CR — Conflicts and lifecycle", () => {
  test("F2-14 adjacent slots same tech+bay → both 201", async () => {
    const { first, secondStart } = await findBackToBackPair("cr-adj-1");
    const firstRes = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(
        DEMO.vehicleAlex,
        first.startTime,
        first.technicianId,
        first.serviceBayId
      ),
    });
    await expectStatus(firstRes, 201, "CR adjacent first");

    const second = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(
        DEMO.vehicleBlair,
        secondStart,
        first.technicianId,
        first.serviceBayId
      ),
    });
    await expectStatus(second, 201, "CR adjacent second");
    const secondBody = await parseJson<{ startTime: string }>(second);
    expect(secondBody.startTime).toBe(secondStart);
  });

  test("F4-2 cancel unknown appointment → 404", async () => {
    const missing = "550e8400-e29b-41d4-a716-446655449995";
    const res = await apiFetch(`/api/v1/appointments/${missing}/cancel`, { method: "POST" });
    await expectProblemCode(res, 404, "NOT_FOUND", "CR cancel unknown");
  });

  test("F5-4 reschedule cancelled → APPOINTMENT_NOT_CONFIRMABLE", async ({}, testInfo) => {
    testInfo.skip(process.env.E2E_KEYCLOAK !== "1", "cancel/reschedule require JWT");
    const { ownerTokenForVehicle } = await import("../support/owner-token.js");
    const token = await ownerTokenForVehicle(DEMO.vehicleAlex);
    const { body } = await bookForJourney("cr-resched-cancel");
    const id = String(body.id);
    await apiFetch(`/api/v1/appointments/${id}/cancel`, { method: "POST", token });

    const dest = await firstAvailableSlot("cr-resched-dest", 1);
    const res = await apiFetch(`/api/v1/appointments/${id}/reschedule`, {
      method: "POST",
      body: { startTime: dest },
      token,
    });
    await expectProblemCode(res, 409, "APPOINTMENT_NOT_CONFIRMABLE", "CR reschedule cancelled");
  });

  test("F2-12 interior overlap same technician → 409", async () => {
    const { startTime, technicianId, serviceBayId } = await findVerifiedBookableStart("cr-overlap");
    const mid = new Date(Date.parse(startTime) + 30 * 60 * 1000)
      .toISOString()
      .replace(/\.\d{3}Z$/, "Z");
    const first = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(DEMO.vehicleAlex, startTime, technicianId, serviceBayId),
    });
    await expectStatus(first, 201, "CR overlap first");
    const second = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(DEMO.vehicleBlair, mid, technicianId, DEMO.bay2),
    });
    await expectProblemCode(second, 409, "BOOKING_CONFLICT", "CR tech overlap");
  });
});