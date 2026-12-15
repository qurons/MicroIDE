package com.microide.backend.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/** PostgreSQL JDBC implementation of {@link UserAccountRepository} backed by {@code V7__users.sql}. */
public class JdbcUserAccountRepository implements UserAccountRepository {

    private final JdbcTemplate jdbc;

    public JdbcUserAccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserAccount create(UserAccount account) {
        String rolesCsv = account.roles().stream().map(Enum::name).sorted().collect(Collectors.joining(","));
        try {
            jdbc.update(
                    """
                    INSERT INTO user_account
                        (id, email, username, display_name, role_title, organization, avatar_color_index, password_hash, roles, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    account.id(),
                    account.email(),
                    account.username(),
                    account.displayName(),
                    account.roleTitle(),
                    account.organization(),
                    account.avatarColorIndex(),
                    account.passwordHash(),
                    rolesCsv,
                    Timestamp.from(account.createdAt()),
                    Timestamp.from(account.updatedAt()));
            return account;
        } catch (DuplicateKeyException e) {
            throw new AuthConflictException("Email or username is already registered.");
        }
    }

    @Override
    public Optional<UserAccount> findById(UUID id) {
        return jdbc.query(
                "SELECT * FROM user_account WHERE id = ?",
                this::mapRow,
                id).stream().findFirst();
    }

    @Override
    public Optional<UserAccount> findByEmail(String normalizedEmail) {
        return jdbc.query(
                "SELECT * FROM user_account WHERE email = ?",
                this::mapRow,
                normalizedEmail).stream().findFirst();
    }

    @Override
    public Optional<UserAccount> findByUsername(String normalizedUsername) {
        return jdbc.query(
                "SELECT * FROM user_account WHERE username = ?",
                this::mapRow,
                normalizedUsername).stream().findFirst();
    }

    @Override
    public long count() {
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM user_account", Long.class);
        return total == null ? 0L : total;
    }

    @Override
    public List<UserAccount> listRecent(int limit) {
        return jdbc.query(
                "SELECT * FROM user_account ORDER BY created_at DESC LIMIT ?",
                this::mapRow,
                Math.max(1, limit));
    }

    @Override
    public UserAccount updateProfile(
            UUID id,
            String displayName,
            String username,
            String roleTitle,
            String organization,
            int avatarColorIndex) {
        Instant now = Instant.now();
        try {
            int updated = jdbc.update(
                    """
                    UPDATE user_account
                    SET display_name = ?, username = ?, role_title = ?, organization = ?, avatar_color_index = ?, updated_at = ?
                    WHERE id = ?
                    """,
                    displayName,
                    username,
                    roleTitle,
                    organization,
                    avatarColorIndex,
                    Timestamp.from(now),
                    id);
            if (updated == 0) {
                throw new UnauthorizedException("user account not found");
            }
            return findById(id).orElseThrow(() -> new UnauthorizedException("user account not found"));
        } catch (DuplicateKeyException e) {
            throw new AuthConflictException("Username is already taken.");
        }
    }

    @Override
    public boolean deleteById(UUID id) {
        // Clean up user-owned records before deleting the account (App Store / Play Store data deletion compliance).
        String ownerId = id.toString();
        jdbc.update("DELETE FROM project WHERE owner_id = ?", ownerId);
        jdbc.update("DELETE FROM build_job WHERE owner_id = ?", ownerId);
        return jdbc.update("DELETE FROM user_account WHERE id = ?", id) > 0;
    }

    private UserAccount mapRow(ResultSet rs, int rowNum) throws SQLException {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        String rawRoles = rs.getString("roles");
        if (rawRoles != null && !rawRoles.isBlank()) {
            Arrays.stream(rawRoles.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(r -> roles.add(Role.valueOf(r)));
        }
        if (roles.isEmpty()) {
            roles.add(Role.USER);
        }
        return new UserAccount(
                rs.getObject("id", UUID.class),
                rs.getString("email"),
                rs.getString("username"),
                rs.getString("display_name"),
                rs.getString("role_title"),
                rs.getString("organization"),
                rs.getInt("avatar_color_index"),
                rs.getString("password_hash"),
                roles,
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }
}
