package com.microide.backend.auth;

import com.microide.backend.audit.AuditEvent;
import com.microide.backend.audit.AuditLogger;
import com.microide.backend.shared.web.ApiPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints (MI-103). The PoC "login" issues tokens for a supplied identity (a stand-in for the
 * OIDC authorization-code exchange against a managed provider); {@code /refresh} rotates the refresh token and
 * {@code /revoke} invalidates it. {@code /me} is protected by {@link AuthFilter} and returns the caller's
 * principal.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/auth")
class AuthController {

    record LoginRequest(String userId, List<String> roles) {
    }

    record TokenRequest(String refreshToken) {
    }

    record PrincipalView(String userId, Set<String> roles) {
    }

    private final TokenService tokens;
    private final AuditLogger audit;

    AuthController(TokenService tokens) {
        this(tokens, new AuditLogger());
    }

    @Autowired
    AuthController(TokenService tokens, AuditLogger audit) {
        this.tokens = tokens;
        this.audit = audit;
    }

    @PostMapping("/token")
    TokenPair login(@RequestBody LoginRequest request) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        if (request.roles() != null) {
            request.roles().forEach(r -> roles.add(Role.valueOf(r)));
        } else {
            roles.add(Role.USER);
        }
        TokenPair issued = tokens.issue(request.userId(), roles);
        audit.record(request.userId(), "auth.token.issue", "session", request.userId(), AuditEvent.AuditOutcome.SUCCESS);
        return issued;
    }

    @PostMapping("/refresh")
    TokenPair refresh(@RequestBody TokenRequest request) {
        TokenPair refreshed = tokens.refresh(request.refreshToken());
        audit.record("token-holder", "auth.token.refresh", "session", "-", AuditEvent.AuditOutcome.SUCCESS);
        return refreshed;
    }

    @PostMapping("/revoke")
    ResponseEntity<Void> revoke(@RequestBody TokenRequest request) {
        tokens.revoke(request.refreshToken());
        audit.record("token-holder", "auth.token.revoke", "session", "-", AuditEvent.AuditOutcome.SUCCESS);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    PrincipalView me(HttpServletRequest request) {
        AuthPrincipal principal = (AuthPrincipal) request.getAttribute(AuthFilter.PRINCIPAL_ATTR);
        if (principal == null) {
            throw new UnauthorizedException("authentication required");
        }
        Set<String> roles = new java.util.LinkedHashSet<>();
        principal.roles().forEach(r -> roles.add(r.name()));
        return new PrincipalView(principal.userId(), roles);
    }
}
