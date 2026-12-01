import { test, expect } from "@playwright/test";
import { bookFirstAvailableSlot, signInWithKeycloak } from "../support/ui-keycloak.js";

const keycloak = process.env.E2E_KEYCLOAK === "1";

test.describe("U3 — Sign in and cancel from UI", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloak, "requires E2E_KEYCLOAK=1, Keycloak compose, API keycloak profile");

  test("book then cancel", async ({ page }) => {
    await signInWithKeycloak(page, "demo-alex", "demo");
    await bookFirstAvailableSlot(page);

    await page.locator('button[data-tab="appointments"]').click();
    await page.locator("#refreshList").click();
    const cancelBtn = page.locator("#appointmentList button:text-is('Cancel')").first();
    await expect(cancelBtn).toBeVisible({ timeout: 15_000 });
    await cancelBtn.click();
    await expect(page.locator("#appointmentList")).toContainText("CANCELLED", { timeout: 15_000 });
  });
});