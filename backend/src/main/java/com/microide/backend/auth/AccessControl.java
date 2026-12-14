package com.microide.backend.auth;

import org.springframework.stereotype.Service;

/**
 * Ownership / role authorization (MI-103). A non-admin principal may only act on resources it owns; this is the
 * reusable guard behind "user boshqa user project'ini o'qiy olmaydi".
 */
@Service
public class AccessControl {

    public void requireOwner(AuthPrincipal principal, String resourceOwnerId) {
        if (principal == null) {
            throw new UnauthorizedException("authentication required");
        }
        if (!principal.isAdmin() && !principal.userId().equals(resourceOwnerId)) {
            throw new ForbiddenException("not the resource owner");
        }
    }
}
