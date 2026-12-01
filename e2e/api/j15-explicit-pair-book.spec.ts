import { test, expect } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import { apiFetch, explicitBookPayload, expectStatus, parseJson } from "../support/api-client.js";
import { findVerifiedBookableStart } from "../support/slots.js";

/** F2-B explicit technician + bay booking. */
test.describe("J15 — Book with explicit pair", () => {
  test("F2-B specified pair → 201", async () => {
    const slot = await findVerifiedBookableStart("j15");
    const res = await apiFetch("/api/v1/appointments", {
      method: "POST",
      body: explicitBookPayload(
        DEMO.vehicleAlex,
        slot.startTime,
        slot.technicianId,
        slot.serviceBayId
      ),
    });
    await expectStatus(res, 201, "F2-B book");
    const body = await parseJson<{
      technicianId: string;
      serviceBayId: string;
      status: string;
    }>(res);
    expect(body.technicianId).toBe(slot.technicianId);
    expect(body.serviceBayId).toBe(slot.serviceBayId);
    expect(body.status).toBe("CONFIRMED");
  });
});