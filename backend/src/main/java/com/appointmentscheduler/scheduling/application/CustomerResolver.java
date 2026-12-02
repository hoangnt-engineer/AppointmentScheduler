package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.config.SchedulingProperties;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/**
 * Resolves the appointment customer per FR-006a: JWT party id, optional body {@code customerId}, else vehicle owner.
 */
@Service
public class CustomerResolver {

    private static final String JWT_CUSTOMER_ID_CLAIM = "customer_id";

    private final boolean enforceCustomerScopedAccess;

    public CustomerResolver(SchedulingProperties schedulingProperties) {
        this.enforceCustomerScopedAccess = schedulingProperties.enforceCustomerScopedAccess();
    }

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

    /** FR-023 / F3-5: list calls need JWT customer or explicit {@code customerId} query param. */
    public UUID resolveForAppointmentList(UUID queryCustomerId) {
        Optional<UUID> tokenCustomer = customerIdFromAccessToken();
        if (tokenCustomer.isPresent()) {
            if (queryCustomerId != null && !queryCustomerId.equals(tokenCustomer.get())) {
                throw SchedulingProblemException.validationError(
                        "customerId does not match the authenticated customer");
            }
            return tokenCustomer.get();
        }
        if (enforceCustomerScopedAccess) {
            throw SchedulingProblemException.accessDenied(
                    "Authentication with customer_id claim is required");
        }
        if (queryCustomerId == null) {
            throw SchedulingProblemException.validationError(
                    "customerId query parameter is required when the call is unauthenticated");
        }
        return queryCustomerId;
    }

    private static Optional<UUID> customerIdFromAccessToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            return Optional.empty();
        }
        Jwt jwt = jwtAuth.getToken();
        String raw = jwt.getClaimAsString(JWT_CUSTOMER_ID_CLAIM);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException invalidUuid) {
            throw SchedulingProblemException.validationError("JWT customer_id claim must be a valid UUID");
        }
    }

    private static void requireMatchesVehicle(UUID resolvedCustomerId, UUID vehicleOwnerCustomerId) {
        if (!resolvedCustomerId.equals(vehicleOwnerCustomerId)) {
            throw SchedulingProblemException.validationError("customerId does not match the vehicle owner");
        }
    }
}