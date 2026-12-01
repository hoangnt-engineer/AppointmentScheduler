import { expect, type Page } from "@playwright/test";

export async function signInWithKeycloak(
  page: Page,
  username: string,
  password: string
): Promise<void> {
  await page.goto("/");
  await page.locator('button[data-tab="auth"]').click();
  await page.locator("#loginBtn").click();
  await page.locator("#username").fill(username);
  await page.locator("#password").fill(password);
  await page.locator("#kc-login").click();
  await expect(page.locator("#authStatus")).toContainText("Signed in", { timeout: 25_000 });
}

export async function bookFirstAvailableSlot(page: Page): Promise<string> {
  await page.locator('button[data-tab="book"]').click();
  await page.locator("#loadSlots").click();
  await expect(page.locator("#startTime option[value]:not([value=''])").first()).toBeVisible({
    timeout: 30_000,
  });
  await page.locator("#bookBtn").click();
  await expect(page.locator("#bookResult")).toContainText('"id"', { timeout: 15_000 });
  const booked = await page.locator("#bookResult").textContent();
  const id = booked?.match(/"id":\s*"([^"]+)"/)?.[1];
  expect(id).toBeTruthy();
  return id!;
}