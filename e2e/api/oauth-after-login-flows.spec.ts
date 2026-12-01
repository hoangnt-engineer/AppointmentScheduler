import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  expectStatus,
  listAppointmentsPath,
  parseJson,
} from "../support/api-client.js";
import { fetchAlexToken, fetchBlairToken, keycloakEnabled } from "../support/auth.js";
import { bookForJourney } from "../support/journey-booking.js";

test.describe("OAuth — after login API flows", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloakEnabled(), "requires E2E_KEYCLOAK=1, Keycloak, API keycloak profile");

  test("Alex JWT: book → list (no customerId) → cancel", async () => {
    const token = await fetchAlexToken();
    const { status, body } = await bookForJourney("oauth-alex", 0, DEMO.vehicleAlex, { token });
    expect(status).toBe(201);
    const appointmentId = String(body.id);

    await test.step("list scoped by JWT", async () => {
      const res = await apiFetch(listAppointmentsPath(), { token });
      await expectStatus(res, 200, "alex jwt list");
      const data = await parseJson<{ appointments?: { id: string }[] }>(res);
      const ids = (data.appointments ?? []).map((a) => a.id);
      expect(ids).toContain(appointmentId);
    });

    await test.step("cancel with JWT", async () => {
      const res = await apiFetch(`/api/v1/appointments/${appointmentId}/cancel`, {
        method: "POST",
        token,
      });
      await expectStatus(res, 200, "alex jwt cancel");
      const cancelled = await parseJson<{ status: string }>(res);
      expect(cancelled.status).toBe("CANCELLED");
    });
  });

  test("Blair JWT list excludes Alex-only booking", async () => {
    const alexBooking = await bookForJourney("oauth-blair-scope", 0, DEMO.vehicleAlex);
    expect(alexBooking.status).toBe(201);
    const alexId = String(alexBooking.body.id);

    const blairToken = await fetchBlairToken();
    const res = await apiFetch(listAppointmentsPath(), { token: blairToken });
    await expectStatus(res, 200, "blair jwt list");
    const data = await parseJson<{ appointments?: { id: string }[] }>(res);
    const ids = (data.appointments ?? []).map((a) => a.id);
    expect(ids).not.toContain(alexId);
  });
});