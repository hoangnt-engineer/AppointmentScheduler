import { defineConfig, devices } from "@playwright/test";

const API_BASE = process.env.E2E_API_BASE ?? "http://localhost:8080";
const UI_BASE = process.env.E2E_UI_BASE ?? "http://localhost:5173";

export default defineConfig({
  testDir: ".",
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  workers: process.env.CI ? 2 : undefined,
  reporter: [["list"]],
  globalSetup: "./global-setup.ts",
  use: {
    trace: "on-first-retry",
  },
  projects: [
    {
      name: "api",
      testMatch: /api\/.*\.spec\.ts/,
      use: {
        baseURL: API_BASE,
      },
    },
    {
      name: "ui",
      testMatch: /ui\/.*\.spec\.ts/,
      use: {
        ...devices["Desktop Chrome"],
        baseURL: UI_BASE,
      },
      webServer: process.env.E2E_UI_WEB_SERVER
        ? undefined
        : {
            command: "npm run dev",
            cwd: "../frontend",
            url: UI_BASE,
            reuseExistingServer: !process.env.CI,
            timeout: 120_000,
          },
    },
  ],
});