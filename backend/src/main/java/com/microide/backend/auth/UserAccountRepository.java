package com.microide.backend.auth;

import java.util.Optional;
import java.util.UUID;

/** Persistence port for MicroIDE user accounts (in-memory for unit tests, PostgreSQL JDBC in production). */
public interface UserAccountRepository {

    UserAccount create(UserAccount account);

    Optional<UserAccount> findById(UUID id);

    Optional<UserAccount> findByEmail(String normalizedEmail);

    Optional<UserAccount> findByUsername(String normalizedUsername);

    UserAccount updateProfile(
            UUID id,
            String displayName,
            String username,
            String roleTitle,
            String organization,
            int avatarColorIndex);
}
