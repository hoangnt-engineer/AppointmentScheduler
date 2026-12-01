import { test } from "@playwright/test";
import { DEMO } from "../support/demo-ids.js";
import { apiFetch, availabilityRangePath, expectProblemCode } from "../support/api-client.js";
import { WIDE_RANGE_FROM, WIDE_RANGE_TO } from "../support/slots.js";

test.describe("J6 — Range query guardrail", () => {
  test("span over 31 days → RANGE_TOO_WIDE", async () => {
    await test.step("step 1: wide range", async () => {
      const res = await apiFetch(
        availabilityRangePath(DEMO.serviceTypeOil, WIDE_RANGE_FROM, WIDE_RANGE_TO)
      );
      await expectProblemCode(res, 400, "RANGE_TOO_WIDE", "step 1 range limit");
    });
  });
});