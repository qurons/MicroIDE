package com.microide.backend.quota;

import com.microide.backend.auth.AuthFilter;
import com.microide.backend.auth.AuthPrincipal;
import com.microide.backend.shared.web.ApiPaths;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

/**
 * Servlet filter enforcing per-user (or per-IP) API rate limits on {@code /api/v1/**} (MI-151).
 * Rejects excess traffic with HTTP 429 RFC 9457 Problem Details + {@code Retry-After} header.
 */
public class RateLimitFilter implements Filter {

    private final RateLimiter limiter;
    private final Clock clock;

    public RateLimitFilter(RateLimiter limiter) {
        this(limiter, Clock.systemUTC());
    }

    public RateLimitFilter(RateLimiter limiter, Clock clock) {
        this.limiter = limiter;
        this.clock = clock;
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String path = request.getRequestURI();
        if (path == null || !path.startsWith(ApiPaths.V1)) {
            chain.doFilter(req, res);
            return;
        }
        String key = resolveKey(request);
        RateLimiter.Decision decision = limiter.tryAcquire(key, clock.instant());
        response.setHeader("X-RateLimit-Remaining", Integer.toString(decision.remaining()));
        if (!decision.allowed()) {
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
            response.setContentType("application/problem+json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(
                    "{\"type\":\"urn:microide:problem:rate_limit_exceeded\",\"title\":\"Too Many Requests\","
                            + "\"status\":429,\"detail\":\"Rate limit exceeded; retry after "
                            + decision.retryAfterSeconds() + "s\"}");
            return;
        }
        chain.doFilter(req, res);
    }

    private static String resolveKey(HttpServletRequest request) {
        Object attr = request.getAttribute(AuthFilter.PRINCIPAL_ATTR);
        if (attr instanceof AuthPrincipal principal) {
            return "user:" + principal.userId();
        }
        String remote = request.getRemoteAddr();
        return "ip:" + (remote == null ? "unknown" : remote);
    }
}
