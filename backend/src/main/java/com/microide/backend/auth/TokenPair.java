package com.microide.backend.auth;

/** Issued token pair (MI-103): short-lived access token + long-lived refresh token. */
public record TokenPair(String accessToken, String refreshToken, long accessExpiresInSeconds) {
}
