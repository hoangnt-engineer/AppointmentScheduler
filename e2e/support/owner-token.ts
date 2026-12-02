import { DEMO } from "./demo-ids.js";
import { fetchAlexToken, fetchBlairToken, keycloakEnabled } from "./auth.js";

/** OAuth Bearer for the customer who owns the demo vehicle (list/cancel/reschedule). */
export async function ownerTokenForVehicle(vehicleId: string): Promise<string> {
  if (!keycloakEnabled()) {
    throw new Error("ownerTokenForVehicle requires E2E_KEYCLOAK=1 (Keycloak + SPRING_PROFILES_ACTIVE=keycloak)");
  }
  if (vehicleId === DEMO.vehicleAlex) {
    return fetchAlexToken();
  }
  if (vehicleId === DEMO.vehicleBlair) {
    return fetchBlairToken();
  }
  throw new Error(`No demo owner token mapping for vehicle ${vehicleId}`);
}