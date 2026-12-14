package com.microide.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

    private final TokenService service = new TokenService("test-secret-key-0123456789abcdef", 60, 3600);

    @Test
    void issueThenVerifyAccess() {
        TokenPair pair = service.issue("alice", Set.of(Role.USER));
        AuthPrincipal principal = service.verify(pair.accessToken());
        assertEquals("alice", principal.userId());
        assertTrue(principal.hasRole(Role.USER));
    }

    @Test
    void refreshCannotBeUsedAsAccessToken() {
        TokenPair pair = service.issue("alice", Set.of(Role.USER));
        assertThrows(UnauthorizedException.class, () -> service.verify(pair.refreshToken()));
    }

    @Test
    void tamperedTokenRejected() {
        TokenPair pair = service.issue("alice", Set.of(Role.USER));
        String tampered = pair.accessToken().substring(0, pair.accessToken().length() - 2) + "xy";
        assertThrows(UnauthorizedException.class, () -> service.verify(tampered));
    }

    @Test
    void expiredTokenRejected() {
        TokenService shortLived = new TokenService("test-secret-key-0123456789abcdef", -5, 3600);
        TokenPair pair = shortLived.issue("alice", Set.of(Role.USER));
        assertThrows(UnauthorizedException.class, () -> shortLived.verify(pair.accessToken()));
    }

    @Test
    void refreshRotatesAndInvalidatesOldRefresh() {
        TokenPair first = service.issue("alice", Set.of(Role.USER));
        TokenPair second = service.refresh(first.refreshToken());
        assertNotEquals(first.accessToken(), second.accessToken());
        // the presented refresh token is now single-use
        assertThrows(UnauthorizedException.class, () -> service.refresh(first.refreshToken()));
    }

    @Test
    void revokeBlocksFurtherRefresh() {
        TokenPair pair = service.issue("alice", Set.of(Role.USER));
        service.revoke(pair.refreshToken());
        assertThrows(UnauthorizedException.class, () -> service.refresh(pair.refreshToken()));
    }
}
