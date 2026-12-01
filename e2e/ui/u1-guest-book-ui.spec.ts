import { test, expect } from "@playwright/test";

test.describe("U1 — Guest books from demo UI", () => {
  test("load slot, book, see in list", async ({ page }) => {
    await page.goto("/");

    await test.step("step 1: guest Book tab", async () => {
      await expect(page.locator('button[data-tab="book"]')).toBeVisible();
      await expect(page.locator("#panel-book")).toHaveClass(/active/);
    });

    await test.step("step 2: load slots and book", async () => {
      await page.locator("#loadSlots").click();
      await expect(page.locator("#startTime option[value]:not([value=''])").first()).toBeVisible({
        timeout: 30_000,
      });
      await page.locator("#bookBtn").click();
      await expect(page.locator("#bookResult")).toContainText('"id"', { timeout: 15_000 });
    });

    const booked = await page.locator("#bookResult").textContent();
    const id = booked?.match(/"id":\s*"([^"]+)"/)?.[1];
    expect(id).toBeTruthy();

    await test.step("step 3: list shows row", async () => {
      await page.locator('button[data-tab="appointments"]').click();
      await page.locator("#refreshList").click();
      await expect(page.locator("#appointmentList")).toContainText(id!, { timeout: 15_000 });
    });
  });
});