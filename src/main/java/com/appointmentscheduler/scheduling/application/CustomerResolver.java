package com.appointmentscheduler.scheduling.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/**
 * Resolves the appointment customer per FR-006a: JWT, optional body customerId, else vehicle owner.
 */
@Service
public class CustomerResolver {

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

    private static Optional<UUID> customerIdFromAccessToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            return Optional.empty();
        }
        Jwt jwt = jwtAuth.getToken();
        String raw = jwt.getClaimAsString("customer_id");
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(UUID.fromString(raw));
    }

    private static void requireMatchesVehicle(UUID resolvedCustomerId, UUID vehicleOwnerCustomerId) {
        if (!resolvedCustomerId.equals(vehicleOwnerCustomerId)) {
            throw new SchedulingProblemException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_ERROR",
                    "customerId does not match the vehicle owner");
        }
    }
}