package com.microide.backend.auth;

import com.microide.backend.storage.ObjectStorage;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Production authentication & profile service: handles account registration, password verification
 * (PBKDF2-HMAC-SHA256), JWT issuance (always {@link Role#USER} on self-registration), and cloud profile updates.
 */
public class AuthService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9_.-]{3,32}$");

    private final UserAccountRepository users;
    private final TokenService tokens;
    private final PasswordHasher hasher;
    private final ObjectStorage storage;

    public AuthService(UserAccountRepository users, TokenService tokens, PasswordHasher hasher) {
        this(users, tokens, hasher, null);
    }

    public AuthService(
            UserAccountRepository users,
            TokenService tokens,
            PasswordHasher hasher,
            ObjectStorage storage) {
        this.users = users;
        this.tokens = tokens;
        this.hasher = hasher;
        this.storage = storage;
    }

    public record AuthResult(TokenPair tokens, UserAccount account) {
    }

    public AuthResult register(String email, String password, String displayName, String username) {
        String normEmail = normalizeEmail(email);
        if (!EMAIL_PATTERN.matcher(normEmail).matches()) {
            throw new IllegalArgumentException("Valid email address is required.");
        }
        String cleanDisplay = (displayName == null || displayName.isBlank())
                ? normEmail.substring(0, normEmail.indexOf('@'))
                : displayName.trim();
        if (cleanDisplay.length() > 64) {
            throw new IllegalArgumentException("Display name must be 64 characters or fewer.");
        }
        String normUsername = normalizeUsername(username, normEmail);
        if (!USERNAME_PATTERN.matcher(normUsername).matches()) {
            throw new IllegalArgumentException("Username must be 3-32 lowercase letters, digits, '.', '_' or '-'.");
        }
        String passwordHash = hasher.hash(password);
        Instant now = Instant.now();
        // Security (P0-03): self-registration ALWAYS assigns Role.USER only; never auto-grant ADMIN.
        Set<Role> assignedRoles = Set.of(Role.USER);
        UserAccount created = users.create(new UserAccount(
                UUID.randomUUID(),
                normEmail,
                normUsername,
                cleanDisplay,
                "Hardware & Firmware Engineer",
                "MicroIDE Lab",
                0,
                passwordHash,
                assignedRoles,
                now,
                now));
        TokenPair pair = tokens.issue(created.id().toString(), created.roles());
        return new AuthResult(pair, created);
    }

    public AuthResult login(String emailOrUsername, String password) {
        if (emailOrUsername == null || emailOrUsername.isBlank() || password == null || password.isEmpty()) {
            throw new UnauthorizedException("invalid credentials");
        }
        String lookup = emailOrUsername.trim().toLowerCase(Locale.ROOT);
        if (lookup.startsWith("@")) {
            lookup = lookup.substring(1);
        }
        Optional<UserAccount> found = lookup.contains("@")
                ? users.findByEmail(lookup)
                : users.findByUsername(lookup);
        UserAccount account = found.orElseThrow(() -> new UnauthorizedException("invalid credentials"));
        if (!hasher.verify(password, account.passwordHash())) {
            throw new UnauthorizedException("invalid credentials");
        }
        TokenPair pair = tokens.issue(account.id().toString(), account.roles());
        return new AuthResult(pair, account);
    }

    public UserAccount getProfile(String principalUserId) {
        UUID id = parsePrincipalUuid(principalUserId);
        return users.findById(id).orElseThrow(() -> new UnauthorizedException("user account not found"));
    }

    public UserAccount updateProfile(
            String principalUserId,
            String displayName,
            String username,
            String roleTitle,
            String organization,
            int avatarColorIndex) {
        UUID id = parsePrincipalUuid(principalUserId);
        UserAccount current = users.findById(id)
                .orElseThrow(() -> new UnauthorizedException("user account not found"));
        String cleanDisplay = (displayName == null || displayName.isBlank()) ? current.displayName() : displayName.trim();
        if (cleanDisplay.length() > 64) {
            throw new IllegalArgumentException("Display name must be 64 characters or fewer.");
        }
        String normUsername = (username == null || username.isBlank())
                ? current.username()
                : username.trim().replaceFirst("^@+", "").toLowerCase(Locale.ROOT);
        if (!USERNAME_PATTERN.matcher(normUsername).matches()) {
            throw new IllegalArgumentException("Username must be 3-32 lowercase letters, digits, '.', '_' or '-'.");
        }
        String cleanRole = (roleTitle == null || roleTitle.isBlank()) ? current.roleTitle() : roleTitle.trim();
        if (cleanRole.length() > 64) {
            throw new IllegalArgumentException("Role title must be 64 characters or fewer.");
        }
        String cleanOrg = (organization == null || organization.isBlank()) ? current.organization() : organization.trim();
        if (cleanOrg.length() > 64) {
            throw new IllegalArgumentException("Organization must be 64 characters or fewer.");
        }
        int clampedColor = Math.max(0, Math.min(avatarColorIndex, 4));
        return users.updateProfile(id, cleanDisplay, normUsername, cleanRole, cleanOrg, clampedColor);
    }

    /** Permanently deletes the authenticated user account and associated cloud data (Play/App Store requirement). */
    public void deleteAccount(String principalUserId) {
        UUID id = parsePrincipalUuid(principalUserId);
        if (!users.deleteById(id)) {
            throw new UnauthorizedException("user account not found");
        }
        if (storage != null) {
            storage.deleteAllByOwner(principalUserId);
        }
    }

    /** Returns false when a registered UUID account has been deleted so its refresh tokens cannot mint new sessions. */
    public boolean isAccountActive(String principalUserId) {
        try {
            UUID id = UUID.fromString(principalUserId);
            return users.findById(id).isPresent();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static UUID parsePrincipalUuid(String userId) {
        try {
            return UUID.fromString(userId);
        } catch (RuntimeException e) {
            throw new UnauthorizedException("user profile unavailable for non-registered principal");
        }
    }

    private static String normalizeEmail(String email) {
        if (email == null) {
            throw new IllegalArgumentException("Email is required.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeUsername(String username, String normalizedEmail) {
        if (username != null && !username.isBlank()) {
            return username.trim().replaceFirst("^@+", "").toLowerCase(Locale.ROOT);
        }
        String local = normalizedEmail.substring(0, normalizedEmail.indexOf('@'))
                .replaceAll("[^a-z0-9_.-]", "_");
        if (local.length() < 3) {
            local = local + "_dev";
        }
        return local.length() > 32 ? local.substring(0, 32) : local;
    }
}
