import { getAccessToken } from "./auth.js";

function authHeaders() {
  const token = getAccessToken();
  if (!token) {
    return {};
  }
  return { Authorization: `Bearer ${token}` };
}

function newIdempotencyKey() {
  return crypto.randomUUID();
}

export async function apiJson(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...authHeaders(),
      ...(options.headers ?? {}),
    },
  });
  const text = await response.text();
  let body = text;
  try {
    body = text ? JSON.parse(text) : null;
  } catch {
    // leave as text
  }
  if (!response.ok) {
    const detail = typeof body === "object" && body !== null ? JSON.stringify(body, null, 2) : text;
    throw new Error(`${response.status} ${response.statusText}\n${detail}`);
  }
  return body;
}

export function availabilityPath(dealershipId, serviceTypeId, from, to) {
  const params = new URLSearchParams({
    serviceTypeId,
    from,
    to,
  });
  return `/api/v1/dealerships/${dealershipId}/availability?${params}`;
}

export function bookPath() {
  return "/api/v1/appointments";
}

export function listPath(customerId) {
  if (!customerId) {
    return "/api/v1/appointments";
  }
  const params = new URLSearchParams({ customerId });
  return `/api/v1/appointments?${params}`;
}

export function cancelPath(appointmentId) {
  return `/api/v1/appointments/${appointmentId}/cancel`;
}

export function reschedulePath(appointmentId) {
  return `/api/v1/appointments/${appointmentId}/reschedule`;
}

export async function bookAppointment(body) {
  return apiJson(bookPath(), {
    method: "POST",
    headers: { "Idempotency-Key": newIdempotencyKey() },
    body: JSON.stringify(body),
  });
}

export async function cancelAppointment(appointmentId) {
  return apiJson(cancelPath(appointmentId), {
    method: "POST",
    headers: { "Idempotency-Key": newIdempotencyKey() },
  });
}

export async function rescheduleAppointment(appointmentId, startTime) {
  return apiJson(reschedulePath(appointmentId), {
    method: "POST",
    body: JSON.stringify({ startTime }),
  });
}