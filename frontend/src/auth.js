const STORAGE_KEY = "demo_access_token";
const PKCE_VERIFIER_KEY = "demo_pkce_verifier";
const OAUTH_STATE_KEY = "demo_oauth_state";
const OAUTH_NONCE_KEY = "demo_oauth_nonce";

export function getAccessToken() {
  return sessionStorage.getItem(STORAGE_KEY);
}

export function clearSession() {
  sessionStorage.removeItem(STORAGE_KEY);
  sessionStorage.removeItem(PKCE_VERIFIER_KEY);
  sessionStorage.removeItem(OAUTH_STATE_KEY);
  sessionStorage.removeItem(OAUTH_NONCE_KEY);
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

function randomBytes(length) {
  return crypto.getRandomValues(new Uint8Array(length));
}

/** RFC 7636: high-entropy code_verifier (43–128 chars). */
function createCodeVerifier() {
  const bytes = randomBytes(32);
  return btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

function createOAuthParam(length = 32) {
  const bytes = randomBytes(length);
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

async function sha256Base64Url(input) {
  const data = new TextEncoder().encode(input);
  const hash = await crypto.subtle.digest("SHA-256", data);
  const b64 = btoa(String.fromCharCode(...new Uint8Array(hash)));
  return b64.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function assertNonceInIdToken(idToken, expectedNonce) {
  const payload = parseJwtPayload(idToken);
  if (!payload || payload.nonce !== expectedNonce) {
    throw new Error("OIDC nonce mismatch");
  }
}

/**
 * OAuth 2.0 authorization code + PKCE (S256) with OIDC state and nonce.
 * @param {import("./config.js").OIDC} oidc
 */
export async function startLogin(oidc) {
  const verifier = createCodeVerifier();
  const state = createOAuthParam(16);
  const nonce = createOAuthParam(16);
  sessionStorage.setItem(PKCE_VERIFIER_KEY, verifier);
  sessionStorage.setItem(OAUTH_STATE_KEY, state);
  sessionStorage.setItem(OAUTH_NONCE_KEY, nonce);

  const challenge = await sha256Base64Url(verifier);
  const params = new URLSearchParams({
    client_id: oidc.clientId,
    redirect_uri: oidc.redirectUri,
    response_type: "code",
    scope: oidc.scopes,
    code_challenge: challenge,
    code_challenge_method: "S256",
    state,
    nonce,
  });
  window.location.href = `${oidc.authority}/protocol/openid-connect/auth?${params}`;
}

/**
 * Token exchange at authorization server (no client secret — public client + PKCE).
 * @param {import("./config.js").OIDC} oidc
 */
export async function finishLoginFromCallback(oidc) {
  const url = new URL(window.location.href);
  const code = url.searchParams.get("code");
  const error = url.searchParams.get("error");
  const returnedState = url.searchParams.get("state");

  if (error) {
    const description = url.searchParams.get("error_description") ?? error;
    throw new Error(`Login failed: ${description}`);
  }
  if (!code) {
    return false;
  }

  const expectedState = sessionStorage.getItem(OAUTH_STATE_KEY);
  if (!expectedState || returnedState !== expectedState) {
    clearSession();
    throw new Error("Invalid OAuth state (CSRF check failed)");
  }

  const verifier = sessionStorage.getItem(PKCE_VERIFIER_KEY);
  const expectedNonce = sessionStorage.getItem(OAUTH_NONCE_KEY);
  if (!verifier) {
    throw new Error("Missing PKCE verifier");
  }
  if (!expectedNonce) {
    throw new Error("Missing OIDC nonce");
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

  if (typeof json.id_token === "string") {
    assertNonceInIdToken(json.id_token, expectedNonce);
  }

  sessionStorage.setItem(STORAGE_KEY, json.access_token);
  sessionStorage.removeItem(PKCE_VERIFIER_KEY);
  sessionStorage.removeItem(OAUTH_STATE_KEY);
  sessionStorage.removeItem(OAUTH_NONCE_KEY);
  window.history.replaceState({}, "", "/");
  return true;
}

/**
 * OIDC RP-initiated logout: end local session and redirect to IdP logout.
 * @param {import("./config.js").OIDC} oidc
 */
export function logout(oidc) {
  clearSession();
  const postLogout = `${window.location.origin}/`;
  const params = new URLSearchParams({
    client_id: oidc.clientId,
    post_logout_redirect_uri: postLogout,
  });
  window.location.href = `${oidc.authority}/protocol/openid-connect/logout?${params}`;
}