package com.appointmentscheduler.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * FR-011a: when no {@link JwtDecoder} is configured, reject {@code Authorization: Bearer} with 401
 * instead of silently treating the caller as anonymous.
 */
@Component
public class RejectBearerWithoutJwtDecoderFilter extends OncePerRequestFilter {

    private final JwtDecoder jwtDecoder;

    RejectBearerWithoutJwtDecoderFilter(org.springframework.beans.factory.ObjectProvider<JwtDecoder> jwtDecoders) {
        this.jwtDecoder = jwtDecoders.getIfAvailable();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (jwtDecoder != null) {
            return true;
        }
        String path = request.getRequestURI();
        return path == null || !path.startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter()
                    .write(
                            """
                            {"type":"about:blank","title":"Unauthorized","status":401,"detail":"Bearer token is not accepted","code":"UNAUTHORIZED"}
                            """
                                    .trim());
            return;
        }
        filterChain.doFilter(request, response);
    }
}