package com.appointmentscheduler.scheduling.application;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/**
 * FR-018a / F3–F5: when a JWT {@code customer_id} is present it must match the appointment owner;
 * anonymous callers may access any appointment (Keyloop demo).
 */
@Service
public class AppointmentCallerPolicy {

    private static final String JWT_CUSTOMER_ID_CLAIM = "customer_id";

    public void requireAccess(UUID appointmentCustomerId) {
        Optional<UUID> tokenCustomer = customerIdFromAccessToken();
        if (tokenCustomer.isPresent() && !tokenCustomer.get().equals(appointmentCustomerId)) {
            throw SchedulingProblemException.accessDenied("You do not have access to this appointment");
        }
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
}