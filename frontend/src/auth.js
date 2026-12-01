const STORAGE_KEY = "demo_access_token";
const PKCE_VERIFIER_KEY = "demo_pkce_verifier";

export function getAccessToken() {
  return sessionStorage.getItem(STORAGE_KEY);
}

export function clearSession() {
  sessionStorage.removeItem(STORAGE_KEY);
  sessionStorage.removeItem(PKCE_VERIFIER_KEY);
}

export function parseJwtPayload(token) {
  const parts = token.split(".");
  if (parts.length < 2) {
    return null;
  }
  const base64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
  const padded = base64 + "=".repeat((4 - (base64.length % 4)) % 4);
  try {
    return JSON.parse(atob(padded));
  } catch {
    return null;
  }
}

/** @returns {{ username: string, customerId?: string, displayName: string, exp?: number } | null} */
export function getSessionUser() {
  const token = getAccessToken();
  if (!token) {
    return null;
  }
  const payload = parseJwtPayload(token);
  if (!payload) {
    return null;
  }
  const given = payload.given_name ?? "";
  const family = payload.family_name ?? "";
  const displayName =
    payload.name?.trim() || `${given} ${family}`.trim() || payload.preferred_username || "Signed-in user";
  return {
    username: payload.preferred_username ?? payload.sub ?? displayName,
    customerId: typeof payload.customer_id === "string" ? payload.customer_id : undefined,
    displayName,
    exp: typeof payload.exp === "number" ? payload.exp : undefined,
  };
}

export function isSessionExpired() {
  const user = getSessionUser();
  if (!user?.exp) {
    return false;
  }
  return user.exp * 1000 < Date.now();
}

function randomString(length) {
  const bytes = crypto.getRandomValues(new Uint8Array(length));
  return Array.from(bytes, (b) => "abcdefghijklmnopqrstuvwxyz0123456789"[b % 36]).join("");
}

async function sha256Base64Url(input) {
  const data = new TextEncoder().encode(input);
  const hash = await crypto.subtle.digest("SHA-256", data);
  const b64 = btoa(String.fromCharCode(...new Uint8Array(hash)));
  return b64.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export async function startLogin(oidc) {
  const verifier = randomString(64);
  sessionStorage.setItem(PKCE_VERIFIER_KEY, verifier);
  const challenge = await sha256Base64Url(verifier);
  const params = new URLSearchParams({
    client_id: oidc.clientId,
    redirect_uri: oidc.redirectUri,
    response_type: "code",
    scope: oidc.scopes,
    code_challenge: challenge,
    code_challenge_method: "S256",
  });
  window.location.href = `${oidc.authority}/protocol/openid-connect/auth?${params}`;
}

export async function finishLoginFromCallback(oidc) {
  const url = new URL(window.location.href);
  const code = url.searchParams.get("code");
  const error = url.searchParams.get("error");
  if (error) {
    throw new Error(`Login failed: ${error}`);
  }
  if (!code) {
    return false;
  }
  const verifier = sessionStorage.getItem(PKCE_VERIFIER_KEY);
  if (!verifier) {
    throw new Error("Missing PKCE verifier");
  }
  const tokenUrl = `${oidc.authority}/protocol/openid-connect/token`;
  const body = new URLSearchParams({
    grant_type: "authorization_code",
    client_id: oidc.clientId,
    redirect_uri: oidc.redirectUri,
    code,
    code_verifier: verifier,
  });
  const response = await fetch(tokenUrl, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body,
  });
  const json = await response.json();
  if (!response.ok) {
    throw new Error(JSON.stringify(json, null, 2));
  }
  sessionStorage.setItem(STORAGE_KEY, json.access_token);
  sessionStorage.removeItem(PKCE_VERIFIER_KEY);
  window.history.replaceState({}, "", "/");
  return true;
}