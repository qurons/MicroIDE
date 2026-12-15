package com.microide.backend.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for MicroIDE user accounts (in-memory for unit tests, PostgreSQL JDBC in production). */
public interface UserAccountRepository {

    UserAccount create(UserAccount account);

    Optional<UserAccount> findById(UUID id);

    Optional<UserAccount> findByEmail(String normalizedEmail);

    Optional<UserAccount> findByUsername(String normalizedUsername);

    long count();

    List<UserAccount> listRecent(int limit);

    UserAccount updateProfile(
            UUID id,
            String displayName,
            String username,
            String roleTitle,
            String organization,
            int avatarColorIndex);

    boolean deleteById(UUID id);
}
