package com.microide.backend.auth;

import java.util.Set;

/** Authenticated principal extracted from a verified access token (MI-103). */
public record AuthPrincipal(String userId, Set<Role> roles) {

    public boolean hasRole(Role role) {
        return roles.contains(role);
    }

    public boolean isAdmin() {
        return hasRole(Role.ADMIN);
    }
}
