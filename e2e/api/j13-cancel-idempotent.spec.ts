import { test, expect } from "@playwright/test";
import { apiFetch, expectStatus, parseJson } from "../support/api-client.js";
import { bookForJourney } from "../support/journey-booking.js";

/** F4-3 cancel twice returns same CANCELLED body. */
test.describe("J13 — Cancel idempotent", () => {
  test("second cancel is 200 unchanged", async () => {
    const { status, body } = await bookForJourney("j13");
    expect(status).toBe(201);
    const id = String(body.id);

    const first = await apiFetch(`/api/v1/appointments/${id}/cancel`, { method: "POST" });
    await expectStatus(first, 200, "first cancel");
    const firstBody = await parseJson<{ status: string }>(first);
    expect(firstBody.status).toBe("CANCELLED");

    const second = await apiFetch(`/api/v1/appointments/${id}/cancel`, { method: "POST" });
    await expectStatus(second, 200, "second cancel");
    const secondBody = await parseJson<{ status: string }>(second);
    expect(secondBody.status).toBe("CANCELLED");
  });
});