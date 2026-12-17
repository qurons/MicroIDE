package com.microide.backend.auth;

import com.microide.backend.audit.AuditEvent;
import com.microide.backend.audit.AuditLogger;
import com.microide.backend.shared.web.ApiPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Production authentication & profile endpoints (MI-103):
 * <ul>
 *   <li>{@code POST /api/v1/auth/register} — creates a PBKDF2-protected user account ({@link Role#USER}) and returns JWTs + profile</li>
 *   <li>{@code POST /api/v1/auth/login} — verifies email/username + password and returns JWTs + profile</li>
 *   <li>{@code GET/PUT /api/v1/auth/profile} — reads/updates the authenticated user's cloud profile</li>
 *   <li>{@code POST /api/v1/auth/refresh} / {@code /revoke} — single-use rotating refresh-token lifecycle</li>
 *   <li>{@code GET /api/v1/auth/me} — returns authenticated principal</li>
 *   <li>{@code POST /api/v1/auth/token} — dev-only stand-in, disabled by default in production ({@code 403})</li>
 * </ul>
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/auth")
class AuthController {

    record LoginRequest(String userId, List<String> roles) {
    }

    record RegisterRequest(String email, String password, String displayName, String username) {
    }

    record PasswordLoginRequest(String emailOrUsername, String password) {
    }

    record UpdateProfileRequest(
            String displayName,
            String username,
            String roleTitle,
            String organization,
            int avatarColorIndex) {
    }

    record ProfileView(
            String id,
            String email,
            String username,
            String displayName,
            String roleTitle,
            String organization,
            int avatarColorIndex) {
        static ProfileView from(UserAccount u) {
            return new ProfileView(
                    u.id().toString(),
                    u.email(),
                    u.username(),
                    u.displayName(),
                    u.roleTitle(),
                    u.organization(),
                    u.avatarColorIndex());
        }
    }

    record AuthResponse(
            String accessToken,
            String refreshToken,
            long expiresInSeconds,
            ProfileView profile) {
        static AuthResponse from(AuthService.AuthResult result) {
            return new AuthResponse(
                    result.tokens().accessToken(),
                    result.tokens().refreshToken(),
                    result.tokens().accessExpiresInSeconds(),
                    ProfileView.from(result.account()));
        }
    }

    record TokenRequest(String refreshToken) {
    }

    record PrincipalView(String userId, Set<String> roles) {
    }

    private final TokenService tokens;
    private final AuthService authService;
    private final AuditLogger audit;
    private final boolean allowDevTokenEndpoint;

    AuthController(TokenService tokens) {
        this(
                tokens,
                new AuthService(new InMemoryUserAccountRepository(), tokens, new PasswordHasher(10_000)),
                new AuditLogger(),
                true);
    }

    @Autowired
    AuthController(
            TokenService tokens,
            AuthService authService,
            AuditLogger audit,
            @Value("${microide.auth.allow-dev-token-endpoint:false}") boolean allowDevTokenEndpoint) {
        this.tokens = tokens;
        this.authService = authService;
        this.audit = audit;
        this.allowDevTokenEndpoint = allowDevTokenEndpoint;
    }

    @PostMapping("/register")
    ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
        AuthService.AuthResult res = authService.register(
                request.email(),
                request.password(),
                request.displayName(),
                request.username());
        audit.record(res.account().id().toString(), "auth.register", "user", res.account().email(), AuditEvent.AuditOutcome.SUCCESS);
        return ResponseEntity.status(HttpStatus.CREATED).body(AuthResponse.from(res));
    }

    @PostMapping("/login")
    AuthResponse passwordLogin(@RequestBody PasswordLoginRequest request) {
        AuthService.AuthResult res = authService.login(request.emailOrUsername(), request.password());
        audit.record(res.account().id().toString(), "auth.login", "session", res.account().email(), AuditEvent.AuditOutcome.SUCCESS);
        return AuthResponse.from(res);
    }

    @GetMapping("/profile")
    ProfileView getProfile(HttpServletRequest request) {
        AuthPrincipal principal = requirePrincipal(request);
        return ProfileView.from(authService.getProfile(principal.userId()));
    }

    @PutMapping("/profile")
    ProfileView updateProfile(HttpServletRequest request, @RequestBody UpdateProfileRequest body) {
        AuthPrincipal principal = requirePrincipal(request);
        UserAccount updated = authService.updateProfile(
                principal.userId(),
                body.displayName(),
                body.username(),
                body.roleTitle(),
                body.organization(),
                body.avatarColorIndex());
        audit.record(principal.userId(), "auth.profile.update", "user", updated.username(), AuditEvent.AuditOutcome.SUCCESS);
        return ProfileView.from(updated);
    }

    @DeleteMapping("/account")
    ResponseEntity<Void> deleteAccount(HttpServletRequest request) {
        AuthPrincipal principal = requirePrincipal(request);
        authService.deleteAccount(principal.userId());
        audit.record(principal.userId(), "auth.account.delete", "user", principal.userId(), AuditEvent.AuditOutcome.SUCCESS);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/token")
    TokenPair login(@RequestBody LoginRequest request) {
        if (!allowDevTokenEndpoint) {
            throw new ForbiddenException("Dev token endpoint is disabled in this environment; use /auth/register or /auth/login.");
        }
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
        TokenPair refreshed = tokens.refresh(request.refreshToken(), authService::isAccountActive);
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
        AuthPrincipal principal = requirePrincipal(request);
        Set<String> roles = new java.util.LinkedHashSet<>();
        principal.roles().forEach(r -> roles.add(r.name()));
        return new PrincipalView(principal.userId(), roles);
    }

    private static AuthPrincipal requirePrincipal(HttpServletRequest request) {
        AuthPrincipal principal = (AuthPrincipal) request.getAttribute(AuthFilter.PRINCIPAL_ATTR);
        if (principal == null) {
            throw new UnauthorizedException("authentication required");
        }
        return principal;
    }
}
