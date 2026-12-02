package com.appointmentscheduler.scheduling.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Resolves the appointment customer per FR-006a: JWT party id, optional body {@code customerId}, else vehicle owner.
 */
@Service
public class CustomerResolver {

    private static final String JWT_CUSTOMER_ID_CLAIM = "customer_id";

    public UUID resolve(UUID requestCustomerId, UUID vehicleOwnerCustomerId) {
        Optional<UUID> tokenCustomer = customerIdFromAccessToken();
        if (tokenCustomer.isPresent()) {
            requireMatchesVehicle(tokenCustomer.get(), vehicleOwnerCustomerId);
            return tokenCustomer.get();
        }
        if (requestCustomerId != null) {
            requireMatchesVehicle(requestCustomerId, vehicleOwnerCustomerId);
            return requestCustomerId;
        }
        return vehicleOwnerCustomerId;
    }

    /** FR-023: list is scoped to the JWT {@code customer_id} (OAuth owner). */
    public UUID resolveForAppointmentList(UUID queryCustomerId) {
        UUID tokenCustomer =
                customerIdFromAccessToken()
                        .orElseThrow(
                                () -> SchedulingProblemException.accessDenied(
                                        "Authentication with customer_id claim is required"));
        if (queryCustomerId != null && !queryCustomerId.equals(tokenCustomer)) {
            throw SchedulingProblemException.validationError(
                    "customerId does not match the authenticated customer");
        }
        return tokenCustomer;
    }

    private static Optional<UUID> customerIdFromAccessToken() {
        return AppointmentCallerPolicy.customerIdFromAccessToken();
    }

    private static void requireMatchesVehicle(UUID resolvedCustomerId, UUID vehicleOwnerCustomerId) {
        if (!resolvedCustomerId.equals(vehicleOwnerCustomerId)) {
            throw SchedulingProblemException.validationError("customerId does not match the vehicle owner");
        }
    }
}