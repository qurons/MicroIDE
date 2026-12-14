package com.microide.backend.auth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Set;
import org.junit.jupiter.api.Test;

class AccessControlTest {

    private final AccessControl access = new AccessControl();

    @Test
    void ownerAllowed() {
        assertDoesNotThrow(() -> access.requireOwner(new AuthPrincipal("alice", Set.of(Role.USER)), "alice"));
    }

    @Test
    void otherUserForbidden() {
        assertThrows(ForbiddenException.class,
                () -> access.requireOwner(new AuthPrincipal("alice", Set.of(Role.USER)), "bob"));
    }

    @Test
    void adminBypassesOwnership() {
        assertDoesNotThrow(() -> access.requireOwner(new AuthPrincipal("root", Set.of(Role.ADMIN)), "bob"));
    }

    @Test
    void nullPrincipalUnauthorized() {
        assertThrows(UnauthorizedException.class, () -> access.requireOwner(null, "alice"));
    }
}
