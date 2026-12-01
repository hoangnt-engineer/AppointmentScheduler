import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  expectStatus,
  listAppointmentsPath,
  parseJson,
} from "../support/api-client.js";
import { bookForJourney } from "../support/journey-booking.js";

/** F3-4 list with status=CANCELLED. */
test.describe("J14 — List with CANCELLED filter", () => {
  test("cancelled row appears only in CANCELLED filter", async () => {
    const { status, body } = await bookForJourney("j14");
    expect(status).toBe(201);
    const id = String(body.id);

    await apiFetch(`/api/v1/appointments/${id}/cancel`, { method: "POST" });

    const cancelledRes = await apiFetch(`${listAppointmentsPath(DEMO.customerAlex)}&status=CANCELLED`);
    await expectStatus(cancelledRes, 200, "cancelled list");
    const cancelled = await parseJson<{ appointments?: { id: string; status: string }[] }>(
      cancelledRes
    );
    expect(cancelled.appointments?.some((a) => a.id === id && a.status === "CANCELLED")).toBe(true);

    const confirmedRes = await apiFetch(`${listAppointmentsPath(DEMO.customerAlex)}&status=CONFIRMED`);
    const confirmed = await parseJson<{ appointments?: { id: string }[] }>(confirmedRes);
    expect(confirmed.appointments?.some((a) => a.id === id)).toBe(false);
  });
});