package com.microide.backend.auth;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Thread-safe in-memory {@link UserAccountRepository} used when no DataSource is configured (unit tests). */
public class InMemoryUserAccountRepository implements UserAccountRepository {

    private final ConcurrentHashMap<UUID, UserAccount> byId = new ConcurrentHashMap<>();

    @Override
    public synchronized UserAccount create(UserAccount account) {
        if (findByEmail(account.email()).isPresent()) {
            throw new AuthConflictException("Email is already registered.");
        }
        if (findByUsername(account.username()).isPresent()) {
            throw new AuthConflictException("Username is already taken.");
        }
        byId.put(account.id(), account);
        return account;
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<UserAccount> findByEmail(String normalizedEmail) {
        return byId.values().stream()
                .filter(u -> u.email().equalsIgnoreCase(normalizedEmail))
                .findFirst();
    }

    @Override
    public Optional<UserAccount> findByUsername(String normalizedUsername) {
        return byId.values().stream()
                .filter(u -> u.username().equalsIgnoreCase(normalizedUsername))
                .findFirst();
    }

    @Override
    public long count() {
        return byId.size();
    }

    @Override
    public List<UserAccount> listRecent(int limit) {
        return byId.values().stream()
                .sorted(Comparator.comparing(UserAccount::createdAt).reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    @Override
    public synchronized UserAccount updateProfile(
            UUID id,
            String displayName,
            String username,
            String roleTitle,
            String organization,
            int avatarColorIndex) {
        UserAccount current = byId.get(id);
        if (current == null) {
            throw new UnauthorizedException("user account not found");
        }
        findByUsername(username)
                .filter(other -> !other.id().equals(id))
                .ifPresent(other -> {
                    throw new AuthConflictException("Username is already taken.");
                });
        UserAccount updated = new UserAccount(
                current.id(),
                current.email(),
                username,
                displayName,
                roleTitle,
                organization,
                avatarColorIndex,
                current.passwordHash(),
                current.roles(),
                current.createdAt(),
                Instant.now());
        byId.put(id, updated);
        return updated;
    }

    @Override
    public synchronized boolean deleteById(UUID id) {
        return byId.remove(id) != null;
    }
}
