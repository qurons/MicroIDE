package com.microide.core.common.security

/**
 * Access/refresh token pair held in [SecureTokenStore] (MI-150).
 * [toString] is intentionally redacted so tokens never leak into logs, crash dumps, or error messages.
 */
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
) {
    override fun toString(): String = "AuthTokens(access=[REDACTED], refresh=[REDACTED])"
}

/**
 * Platform-backed secure credential store (MI-150, MASVS-STORAGE-1).
 *
 * Authentication tokens MUST ONLY be stored via this contract (Android Keystore AES-GCM / iOS Keychain) and
 * NEVER in plain `Preferences` or SQLDelight tables.
 */
interface SecureTokenStore {
    fun read(): AuthTokens?
    fun save(tokens: AuthTokens)
    fun clear()
}

/** Volatile in-memory [SecureTokenStore] for unit tests, previews, and unauthenticated sessions. */
class InMemorySecureTokenStore : SecureTokenStore {
    private var current: AuthTokens? = null

    override fun read(): AuthTokens? = current

    override fun save(tokens: AuthTokens) {
        current = tokens
    }

    override fun clear() {
        current = null
    }
}
