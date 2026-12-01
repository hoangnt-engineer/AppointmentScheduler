import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  availabilityCheckPath,
  bookPayload,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { bookForJourney } from "../support/journey-booking.js";
import { firstAvailableSlot } from "../support/slots.js";

/** Core requirement 3 — persistent confirmed appointment record. */
test.describe("CR3 — Confirmed appointment record", () => {
  test("main: 201 associates customer, vehicle, technician, bay", async () => {
    const { status, body } = await bookForJourney("cr3-record");
    expect(status).toBe(201);
    expect(body.status).toBe("CONFIRMED");
    expect(body.customerId).toBe(DEMO.customerAlex);
    expect(body.vehicleId).toBe(DEMO.vehicleAlex);
    expect(body.dealershipId).toBe(DEMO.dealershipId);
    expect(body.serviceTypeId).toBe(DEMO.serviceTypeOil);
    expect(body.technicianId).toBeTruthy();
    expect(body.serviceBayId).toBeTruthy();
    expect(body.startTime).toBeTruthy();
    expect(body.endTime).toBeTruthy();
    expect(body.id).toBeTruthy();
  });

  test("main: GET by id matches created record", async () => {
    const { body: booked } = await bookForJourney("cr3-get");
    const id = String(booked.id);
    const res = await apiFetch(`/api/v1/appointments/${id}`);
    await expectStatus(res, 200, "CR3 get");
    const got = await parseJson<Record<string, unknown>>(res);
    expect(got.id).toBe(id);
    expect(got.status).toBe("CONFIRMED");
    expect(got.startTime).toBe(booked.startTime);
    expect(got.technicianId).toBe(booked.technicianId);
    expect(got.serviceBayId).toBe(booked.serviceBayId);
  });

  test("edge US1-5: auto-assign matches availability check pair", async () => {
    const slot = await firstAvailableSlot("cr3-tiebreak");
    const checkRes = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, slot));
    const check = await parseJson<{ technicianId: string; serviceBayId: string }>(checkRes);
    const bookRes = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: bookPayload(DEMO.vehicleAlex, slot),
    });
    await expectStatus(bookRes, 201, "CR3 tie-break book");
    const booked = await parseJson<{ technicianId: string; serviceBayId: string }>(bookRes);
    expect(booked.technicianId).toBe(check.technicianId);
    expect(booked.serviceBayId).toBe(check.serviceBayId);
  });
});