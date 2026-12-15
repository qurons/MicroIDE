package com.microide.backend.auth;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Extracts and verifies the bearer access token into an {@link AuthPrincipal} request attribute (MI-103).
 * Protected paths reject missing/invalid credentials with a 401 Problem Details. Registered on the security
 * chain in production; tested here in isolation via standalone MockMvc so existing (unauthenticated) tests are
 * unaffected.
 */
public class AuthFilter implements Filter {

    public static final String PRINCIPAL_ATTR = "microide.principal";
    private static final List<String> PROTECTED_PREFIXES = List.of(
            "/api/v1/auth/me",
            "/api/v1/auth/profile",
            "/api/v1/auth/account",
            "/api/v1/admin",
            "/api/v1/projects",
            "/api/v1/builds");

    private final TokenService tokens;

    public AuthFilter(TokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String path = request.getRequestURI();
        boolean protectedPath = PROTECTED_PREFIXES.stream().anyMatch(path::startsWith);

        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            try {
                request.setAttribute(PRINCIPAL_ATTR, tokens.verify(auth.substring("Bearer ".length()).trim()));
                chain.doFilter(req, res);
                return;
            } catch (UnauthorizedException e) {
                if (protectedPath) {
                    deny(response, e.getMessage());
                    return;
                }
            }
        }
        if (protectedPath) {
            deny(response, "authentication required");
            return;
        }
        chain.doFilter(req, res);
    }

    private void deny(HttpServletResponse response, String detail) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"urn:microide:problem:unauthorized\",\"title\":\"Unauthorized\",\"status\":401,\"detail\":\""
                + detail.replace("\"", "'") + "\"}");
    }
}
