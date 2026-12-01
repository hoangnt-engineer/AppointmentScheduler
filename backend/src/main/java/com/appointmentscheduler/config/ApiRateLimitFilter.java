package com.appointmentscheduler.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * In-app rate limit (production also uses gateway). Mimics integrator-facing 429 budgets from
 * gateway-rate-limit.md.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private final SchedulingProperties schedulingProperties;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public ApiRateLimitFilter(SchedulingProperties schedulingProperties) {
        this.schedulingProperties = schedulingProperties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!schedulingProperties.rateLimitEnabled()) {
            return true;
        }
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/v1/")) {
            return true;
        }
        String method = request.getMethod();
        if (HttpMethod.POST.matches(method) && "/api/v1/appointments".equals(path)) {
            return false;
        }
        return !HttpMethod.GET.matches(method) || !path.contains("/availability");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String bucket = clientKey(request);
        int limit = resolveLimit(request);
        if (!allow(bucket, limit)) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter()
                    .write(
                            "{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                                    + "\"detail\":\"Rate limit exceeded; retry after 60 seconds\","
                                    + "\"code\":\"RATE_LIMIT_EXCEEDED\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private int resolveLimit(HttpServletRequest request) {
        if (HttpMethod.POST.matches(request.getMethod())) {
            return schedulingProperties.rateLimitBookPostPerMinute();
        }
        return schedulingProperties.rateLimitAvailabilityGetPerMinute();
    }

    private static String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }

    private boolean allow(String key, int limitPerMinute) {
        long windowStart = Instant.now().getEpochSecond() / 60;
        String composite = key + "@" + windowStart;
        WindowCounter counter = counters.computeIfAbsent(composite, ignored -> new WindowCounter(windowStart));
        return counter.incrementAndGet() <= limitPerMinute;
    }

    private static final class WindowCounter {
        private final long windowMinute;
        private int count;

        private WindowCounter(long windowMinute) {
            this.windowMinute = windowMinute;
        }

        private synchronized int incrementAndGet() {
            return ++count;
        }
    }
}