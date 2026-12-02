import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  availabilityCheckPath,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { keycloakEnabled } from "../support/auth.js";
import { ownerTokenForVehicle } from "../support/owner-token.js";
import { bookForJourney } from "../support/journey-booking.js";

test.describe("J7 — Cancel frees capacity", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloakEnabled(), "cancel requires JWT (E2E_KEYCLOAK=1)");

  test("book cancel bookable again", async () => {
    const token = await ownerTokenForVehicle(DEMO.vehicleAlex);
    let appointmentId: string;
    let slot: string;

    await test.step("step 1: book → 201", async () => {
      const { status, body, startTime } = await bookForJourney("j7");
      slot = startTime;
      expect(status).toBe(201);
      appointmentId = String(body.id);
    });

    await test.step("step 2: cancel → CANCELLED", async () => {
      const res = await apiFetch(`/api/v1/appointments/${appointmentId}/cancel`, { method: "POST", token });
      await expectStatus(res, 200, "step 2 cancel");
      const body = await parseJson<{ status: string }>(res);
      expect(body.status).toBe("CANCELLED");
    });

    await test.step("step 3: slot bookable again", async () => {
      const res = await apiFetch(availabilityCheckPath(DEMO.serviceTypeOil, slot));
      await expectStatus(res, 200, "step 3 check");
      const data = await parseJson<{ bookable: boolean }>(res);
      expect(data.bookable).toBe(true);
    });
  });
});