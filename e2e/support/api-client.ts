import { DEMO } from "./demo-ids.js";

export const API_BASE = (process.env.E2E_API_BASE ?? "http://localhost:8080").replace(/\/$/, "");

export type ApiOptions = {
  method?: string;
  body?: unknown;
  token?: string;
  idempotencyKey?: string;
};

export async function apiFetch(path: string, options: ApiOptions = {}): Promise<Response> {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  if (options.token) {
    headers.Authorization = `Bearer ${options.token}`;
  }
  if (options.idempotencyKey) {
    headers["Idempotency-Key"] = options.idempotencyKey;
  }
  return fetch(`${API_BASE}${path}`, {
    method: options.method ?? (options.body !== undefined ? "POST" : "GET"),
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });
}

export async function parseJson<T = unknown>(res: Response): Promise<T> {
  const text = await res.text();
  if (!text) {
    return {} as T;
  }
  return JSON.parse(text) as T;
}

export async function expectStatus(res: Response, status: number, label: string): Promise<void> {
  if (res.status !== status) {
    const body = await res.text();
    throw new Error(`${label}: expected HTTP ${status}, got ${res.status}: ${body}`);
  }
}

export async function expectProblemCode(
  res: Response,
  status: number,
  code: string,
  label: string
): Promise<void> {
  const text = await res.text();
  if (res.status !== status) {
    throw new Error(`${label}: expected HTTP ${status}, got ${res.status}: ${text}`);
  }
  const body = JSON.parse(text) as { code?: string };
  if (body.code !== code) {
    throw new Error(`${label}: expected problem code ${code}, got ${body.code ?? "(none)"}`);
  }
}

export function bookPayload(
  vehicleId: string,
  startTime: string,
  serviceTypeId = DEMO.serviceTypeOil
): Record<string, string> {
  return {
    vehicleId,
    serviceTypeId,
    dealershipId: DEMO.dealershipId,
    startTime,
  };
}

export function explicitBookPayload(
  vehicleId: string,
  startTime: string,
  technicianId: string,
  serviceBayId: string,
  serviceTypeId = DEMO.serviceTypeOil
): Record<string, string> {
  return {
    ...bookPayload(vehicleId, startTime, serviceTypeId),
    technicianId,
    serviceBayId,
  };
}

export function availabilityRangePath(
  serviceTypeId: string,
  from: string,
  to: string
): string {
  const q = new URLSearchParams({ serviceTypeId, from, to });
  return `/api/v1/dealerships/${DEMO.dealershipId}/availability?${q}`;
}

export function availabilityCheckPath(serviceTypeId: string, startTime: string): string {
  const q = new URLSearchParams({ serviceTypeId, startTime });
  return `/api/v1/dealerships/${DEMO.dealershipId}/availability/check?${q}`;
}

export function listAppointmentsPath(customerId?: string): string {
  if (!customerId) {
    return "/api/v1/appointments";
  }
  return `/api/v1/appointments?customerId=${customerId}`;
}

export async function bookAppointment(
  startTime: string,
  vehicleId = DEMO.vehicleAlex,
  extra?: ApiOptions
): Promise<{ status: number; body: Record<string, unknown> }> {
  const res = await apiFetch("/api/v1/appointments", {
    method: "POST",
    body: bookPayload(vehicleId, startTime),
    ...extra,
  });
  const body = await parseJson<Record<string, unknown>>(res);
  return { status: res.status, body };
}