import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import {
  apiFetch,
  bookPayload,
  expectProblemCode,
  expectStatus,
} from "../support/api-client.js";
import { fetchAlexToken, fetchBlairToken, keycloakEnabled } from "../support/auth.js";
import { bookForJourney } from "../support/journey-booking.js";
import { firstAvailableSlot } from "../support/slots.js";

test.describe("J4 — Optional JWT does not block guest; bad token fails", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloakEnabled(), "requires E2E_KEYCLOAK=1 and keycloak Spring profile");

  test("auth matrix", async () => {
    await test.step("step 1: POST without Authorization → 201", async () => {
      const { status } = await bookForJourney("j4-guest", 0, DEMO.vehicleAlex);
      expect(status).toBe(201);
    });

    await test.step("step 2: garbage Bearer → 401", async () => {
      const startTime = await firstAvailableSlot("j4-bad", 1);
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body: bookPayload(DEMO.vehicleAlex, startTime),
        token: "not-a-jwt",
      });
      await expectStatus(res, 401, "step 2 bad token");
    });

    const alexToken = await fetchAlexToken();

    await test.step("step 3: valid JWT owner matches vehicle → 201", async () => {
      const { status } = await bookForJourney("j4-alex", 2, DEMO.vehicleAlex, { token: alexToken });
      expect(status).toBe(201);
    });

    const blairToken = await fetchBlairToken();

    await test.step("step 4: JWT owner ≠ vehicle owner → 400", async () => {
      const startTime = await firstAvailableSlot("j4-mismatch", 3);
      const res = await apiFetch("/api/v1/appointments", {
        method: "POST",
        body: bookPayload(DEMO.vehicleAlex, startTime),
        token: blairToken,
      });
      await expectProblemCode(res, 400, "VALIDATION_ERROR", "step 4 jwt mismatch");
    });
  });
});