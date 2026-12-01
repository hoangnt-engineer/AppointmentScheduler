package com.appointmentscheduler.config;

import java.util.function.Supplier;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** {@code /api/v1/admin/**} requires JWT with {@link OAuthSecuritySupport#ADMIN_SCOPE}. */
class AdminScopeAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    private static final SimpleGrantedAuthority ADMIN_AUTHORITY =
            new SimpleGrantedAuthority("SCOPE_" + OAuthSecuritySupport.ADMIN_SCOPE);

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        String path = context.getRequest().getRequestURI();
        if (path == null || !path.startsWith("/api/v1/admin/")) {
            return new AuthorizationDecision(true);
        }
        Authentication auth = authentication.get();
        if (!(auth instanceof JwtAuthenticationToken)) {
            return new AuthorizationDecision(false);
        }
        boolean allowed = auth.getAuthorities().contains(ADMIN_AUTHORITY);
        return new AuthorizationDecision(allowed);
    }
}