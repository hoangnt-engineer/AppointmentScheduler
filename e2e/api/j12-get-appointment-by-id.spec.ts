import { test, expect } from "@playwright/test";
import {
  apiFetch,
  expectProblemCode,
  expectStatus,
  parseJson,
} from "../support/api-client.js";
import { bookForJourney } from "../support/journey-booking.js";

/** F3-1 read after book; F3-2 unknown id. */
test.describe("J12 — GET appointment by id", () => {
  test("F3-1 booked appointment returns CONFIRMED", async () => {
    const { status, body, startTime: slot } = await bookForJourney("j12");
    expect(status).toBe(201);
    const id = String(body.id);

    const res = await apiFetch(`/api/v1/appointments/${id}`);
    await expectStatus(res, 200, "F3-1 get");
    const got = await parseJson<{ id: string; status: string; startTime: string }>(res);
    expect(got.id).toBe(id);
    expect(got.status).toBe("CONFIRMED");
    expect(got.startTime).toBe(slot);
  });

  test("F3-2 unknown appointment → 404", async () => {
    const missing = "550e8400-e29b-41d4-a716-446655449997";
    const res = await apiFetch(`/api/v1/appointments/${missing}`);
    await expectProblemCode(res, 404, "NOT_FOUND", "F3-2 unknown");
  });
});