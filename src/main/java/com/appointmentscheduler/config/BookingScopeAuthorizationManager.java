package com.appointmentscheduler.config;

import java.util.function.Supplier;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * POST /api/v1/appointments: anonymous callers stay allowed (FR-011a); authenticated JWT must include
 * {@link OAuthSecuritySupport#BOOKING_SCOPE} (US4 F7-1).
 */
class BookingScopeAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

  private static final SimpleGrantedAuthority BOOKING_AUTHORITY =
          new SimpleGrantedAuthority("SCOPE_" + OAuthSecuritySupport.BOOKING_SCOPE);

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        if (!requiresBookingScope(context)) {
            return new AuthorizationDecision(true);
        }
        Authentication auth = authentication.get();
        if (!(auth instanceof JwtAuthenticationToken)) {
            return new AuthorizationDecision(true);
        }
        boolean allowed = auth.getAuthorities().contains(BOOKING_AUTHORITY);
        return new AuthorizationDecision(allowed);
    }

    private static boolean requiresBookingScope(RequestAuthorizationContext context) {
        if (!HttpMethod.POST.matches(context.getRequest().getMethod())) {
            return false;
        }
        String path = context.getRequest().getRequestURI();
        if (path == null) {
            return false;
        }
        if ("/api/v1/appointments".equals(path)) {
            return true;
        }
        if (!path.startsWith("/api/v1/appointments/")) {
            return false;
        }
        return path.endsWith("/cancel") || path.endsWith("/reschedule");
    }
}