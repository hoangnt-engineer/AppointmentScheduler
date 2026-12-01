import { bookAppointment, type ApiOptions } from "./api-client.js";
import { firstAvailableSlot } from "./slots.js";

export async function bookForJourney(
  journeyKey: string,
  slotIndex = 0,
  vehicleId?: string,
  extra?: ApiOptions
): Promise<{ startTime: string; status: number; body: Record<string, unknown> }> {
  const startTime = await firstAvailableSlot(journeyKey, slotIndex);
  const result = await bookAppointment(startTime, vehicleId, extra);
  return { startTime, ...result };
}