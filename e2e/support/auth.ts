const KEYCLOAK_TOKEN_URL =
  process.env.E2E_KEYCLOAK_TOKEN_URL ??
  "http://localhost:8081/realms/appointment-scheduler/protocol/openid-connect/token";

const CLIENT_ID = "appointment-scheduler-api";

async function fetchPasswordToken(username: string, password: string): Promise<string> {
  const body = new URLSearchParams({
    grant_type: "password",
    client_id: CLIENT_ID,
    username,
    password,
    scope: "openid scheduling:book",
  });
  const res = await fetch(KEYCLOAK_TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body,
  });
  const json = (await res.json()) as { access_token?: string; error?: string };
  if (!res.ok || !json.access_token) {
    throw new Error(`Keycloak token failed for ${username}: ${JSON.stringify(json)}`);
  }
  return json.access_token;
}

export function keycloakEnabled(): boolean {
  return process.env.E2E_KEYCLOAK === "1";
}

export async function fetchAlexToken(): Promise<string> {
  return fetchPasswordToken("demo-alex", "demo");
}

export async function fetchBlairToken(): Promise<string> {
  return fetchPasswordToken("demo-blair", "demo");
}