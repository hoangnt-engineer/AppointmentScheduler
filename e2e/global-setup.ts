const API_BASE = (process.env.E2E_API_BASE ?? "http://localhost:8080").replace(/\/$/, "");
const KEYCLOAK_WELL_KNOWN =
  process.env.E2E_KEYCLOAK_WELL_KNOWN ??
  "http://localhost:8081/realms/appointment-scheduler/.well-known/openid-configuration";

async function waitForOk(url: string, label: string, attempts = 60, delayMs = 2000): Promise<void> {
  let lastError = "";
  for (let i = 0; i < attempts; i++) {
    try {
      const res = await fetch(url);
      if (res.ok) {
        return;
      }
      lastError = `${res.status} ${await res.text()}`;
    } catch (e) {
      lastError = String(e);
    }
    await new Promise((r) => setTimeout(r, delayMs));
  }
  throw new Error(`${label} not ready at ${url}: ${lastError}`);
}

export default async function globalSetup(): Promise<void> {
  await waitForOk(`${API_BASE}/actuator/health`, "API health");
  if (process.env.E2E_KEYCLOAK === "1") {
    await waitForOk(KEYCLOAK_WELL_KNOWN, "Keycloak OIDC");
  }
}