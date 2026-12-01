import { test, expect } from "@playwright/test";
import { bookFirstAvailableSlot, signInWithKeycloak } from "../support/ui-keycloak.js";

const keycloak = process.env.E2E_KEYCLOAK === "1";

test.describe("U2 — Sign in with Keycloak, book as Alex", () => {
  test.describe.configure({ tag: "@oauth" });
  test.skip(!keycloak, "requires E2E_KEYCLOAK=1, Keycloak compose, API keycloak profile");

  test("PKCE login and book", async ({ page }) => {
    await signInWithKeycloak(page, "demo-alex", "demo");
    await bookFirstAvailableSlot(page);

    await page.locator('button[data-tab="appointments"]').click();
    await page.locator("#refreshList").click();
    await expect(page.locator("#appointmentList li").first()).toBeVisible({ timeout: 15_000 });
  });
});