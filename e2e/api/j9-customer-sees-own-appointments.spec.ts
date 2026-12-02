import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  expectStatus,
  listAppointmentsPath,
  parseJson,
} from "../support/api-client.js";
import { fetchBlairToken, keycloakEnabled } from "../support/auth.js";
import { ownerTokenForVehicle } from "../support/owner-token.js";
import { bookForJourney } from "../support/journey-booking.js";

test.describe("J9 — Customer sees own appointments", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloakEnabled(), "list requires JWT customer_id (E2E_KEYCLOAK=1)");

  test("JWT list includes new booking for owner", async () => {
    let appointmentId: string;
    const token = await ownerTokenForVehicle(DEMO.vehicleAlex);

    await test.step("step 1: book Alex vehicle", async () => {
      const { status, body } = await bookForJourney("j9", 0, DEMO.vehicleAlex);
      expect(status).toBe(201);
      appointmentId = String(body.id);
    });

    await test.step("step 2: GET with Alex JWT", async () => {
      const res = await apiFetch(listAppointmentsPath(), { token });
      await expectStatus(res, 200, "step 2 alex list");
      const data = await parseJson<{ appointments?: { id: string }[] }>(res);
      const ids = (data.appointments ?? []).map((a) => a.id);
      expect(ids).toContain(appointmentId!);
    });
  });

  test("Blair JWT list excludes Alex appointment", async () => {
    const { status, body } = await bookForJourney("j9-jwt", 0, DEMO.vehicleAlex);
    expect(status).toBe(201);
    const alexAppointmentId = String(body.id);

    const token = await fetchBlairToken();
    const res = await apiFetch(listAppointmentsPath(), { token });
    await expectStatus(res, 200, "blair list");
    const data = await parseJson<{ appointments?: { id: string }[] }>(res);
    const ids = (data.appointments ?? []).map((a) => a.id);
    expect(ids).not.toContain(alexAppointmentId);
  });
});