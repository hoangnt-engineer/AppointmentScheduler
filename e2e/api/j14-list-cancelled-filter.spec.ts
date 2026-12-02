import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  expectStatus,
  listAppointmentsPath,
  parseJson,
} from "../support/api-client.js";
import { keycloakEnabled } from "../support/auth.js";
import { ownerTokenForVehicle } from "../support/owner-token.js";
import { bookForJourney } from "../support/journey-booking.js";

/** F3-4 list with status=CANCELLED (JWT-scoped). */
test.describe("J14 — List with CANCELLED filter", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloakEnabled(), "list/cancel require JWT (E2E_KEYCLOAK=1)");

  test("cancelled row appears only in CANCELLED filter", async () => {
    const token = await ownerTokenForVehicle(DEMO.vehicleAlex);
    const { status, body } = await bookForJourney("j14");
    expect(status).toBe(201);
    const id = String(body.id);

    await apiFetch(`/api/v1/appointments/${id}/cancel`, { method: "POST", token });

    const cancelledRes = await apiFetch(`${listAppointmentsPath()}?status=CANCELLED`, { token });
    await expectStatus(cancelledRes, 200, "cancelled list");
    const cancelled = await parseJson<{ appointments?: { id: string; status: string }[] }>(
      cancelledRes
    );
    expect(cancelled.appointments?.some((a) => a.id === id && a.status === "CANCELLED")).toBe(true);

    const confirmedRes = await apiFetch(`${listAppointmentsPath()}?status=CONFIRMED`, { token });
    const confirmed = await parseJson<{ appointments?: { id: string }[] }>(confirmedRes);
    expect(confirmed.appointments?.some((a) => a.id === id)).toBe(false);
  });
});