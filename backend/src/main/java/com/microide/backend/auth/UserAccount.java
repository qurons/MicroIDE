package com.microide.backend.auth;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Persistent MicroIDE user account and cloud-synced developer profile. */
public record UserAccount(
        UUID id,
        String email,
        String username,
        String displayName,
        String roleTitle,
        String organization,
        int avatarColorIndex,
        String passwordHash,
        Set<Role> roles,
        Instant createdAt,
        Instant updatedAt) {
}
