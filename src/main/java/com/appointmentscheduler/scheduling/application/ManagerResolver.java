package com.appointmentscheduler.scheduling.application;

import com.appointmentscheduler.config.OAuthSecuritySupport;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/** US5 backlog: resolve manager tenancy from JWT for admin stub APIs (T110). */
@Service
public class ManagerResolver {

    public void requireManagerForDealership(UUID dealershipId) {
        UUID managerDealership =
                managerDealershipFromToken()
                        .orElseThrow(() -> SchedulingProblemException.accessDenied("Manager authentication is required"));
        if (!managerDealership.equals(dealershipId)) {
            throw SchedulingProblemException.accessDenied("Manager cannot modify another dealership's resources");
        }
    }

    private static Optional<UUID> managerDealershipFromToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            return Optional.empty();
        }
        Jwt jwt = jwtAuth.getToken();
        String raw = jwt.getClaimAsString(OAuthSecuritySupport.MANAGER_DEALERSHIP_CLAIM);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException invalidUuid) {
            throw SchedulingProblemException.validationError(
                    "JWT manager_dealership_id claim must be a valid UUID");
        }
    }
}