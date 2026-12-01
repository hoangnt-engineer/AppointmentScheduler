import { test, expect } from "@playwright/test";
import { bookFirstAvailableSlot, signInWithKeycloak } from "../support/ui-keycloak.js";

const keycloak = process.env.E2E_KEYCLOAK === "1";

test.describe("U4 — After login: JWT on list (no customerId query)", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloak, "requires E2E_KEYCLOAK=1, Keycloak compose, API keycloak profile");

  test("book with session, list uses Bearer", async ({ page }) => {
    const listRequests: { url: string; auth?: string }[] = [];
    page.on("request", (req) => {
      if (req.method() === "GET" && req.url().includes("/api/v1/appointments")) {
        listRequests.push({
          url: req.url(),
          auth: req.headers().authorization,
        });
      }
    });

    await signInWithKeycloak(page, "demo-alex", "demo");
    await bookFirstAvailableSlot(page);

    await page.locator('button[data-tab="appointments"]').click();
    await page.locator("#refreshList").click();
    await expect(page.locator("#appointmentList li").first()).toBeVisible({ timeout: 15_000 });

    expect(listRequests.length).toBeGreaterThan(0);
    const last = listRequests[listRequests.length - 1]!;
    expect(last.auth).toMatch(/^Bearer /);
    expect(last.url).not.toMatch(/customerId=/);
  });
});