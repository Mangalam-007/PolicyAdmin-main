package com.profilenexus.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private static final Set<String> METHODS = Set.of(
            "GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE");
    private static final Set<String> STATIC_ROUTES = Set.of(
            "/api/auth/login", "/api/auth/logout", "/api/auth/register", "/api/auth/csrf", "/api/auth/me",
            "/api/policies", "/api/policies/deleted", "/api/policies/import/preview", "/api/policies/import/commit",
            "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness");
    private static final Set<String> POLICY_TEMPLATES = Set.of(
            "/api/policies/{id}", "/api/policies/deleted/{id}",
            "/api/policies/{id}/restore", "/api/policies/{id}/history");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long started = System.nanoTime();
        boolean failed = false;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException | Error ex) {
            failed = true;
            throw ex;
        } finally {
            // Existing controllers are synchronous. Do not claim an async request has completed.
            if (!request.isAsyncStarted()) {
                int status = failed && response.getStatus() < 500 ? 500 : response.getStatus();
                logCompletion(request, status, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            }
        }
    }

    private void logCompletion(HttpServletRequest request, int status, long durationMs) {
        Map<String, String> previous = MDC.getCopyOfContextMap();
        try {
            MDC.put("event", "request_completed");
            MDC.put("method", METHODS.contains(request.getMethod()) ? request.getMethod() : "OTHER");
            MDC.put("route", safeRoute(request));
            MDC.put("status", Integer.toString(status));
            MDC.put("durationMs", Long.toString(durationMs));
            // Deliberately no exception, body, header, query string, or user value in this event.
            if (status >= 500) {
                LOG.warn("request_completed");
            } else {
                LOG.info("request_completed");
            }
        } finally {
            if (previous == null) {
                MDC.clear();
            } else {
                MDC.setContextMap(previous);
            }
        }
    }

    private String safeRoute(HttpServletRequest request) {
        Object matched = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (matched != null) {
            String template = matched.toString();
            if (STATIC_ROUTES.contains(template) || POLICY_TEMPLATES.contains(template)) {
                return template;
            }
        }
        // Login/logout and security rejections may not reach Spring MVC. Only known constants
        // are allowed as a fallback; never log the supplied URL for an unknown request.
        String path = request.getRequestURI();
        return STATIC_ROUTES.contains(path) ? path : "unmatched";
    }
}
