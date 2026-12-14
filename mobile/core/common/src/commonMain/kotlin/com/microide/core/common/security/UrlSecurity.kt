package com.microide.core.common.security

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult

/**
 * Enforces HTTPS transport security on backend base URLs (MI-150, MASVS-NETWORK-1).
 * Production builds must pass `allowLocalhostCleartext = false`; debug/emulator builds may opt in to
 * `http://` ONLY for loopback addresses (`localhost`, `127.0.0.1`, `10.0.2.2`).
 */
object UrlSecurity {

    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2", "[::1]")

    fun validateBaseUrl(url: String, allowLocalhostCleartext: Boolean = false): AppResult<String> {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return AppResult.failure(AppError.Validation("baseUrl", "blank_url"))
        }
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) {
            return AppResult.failure(AppError.Validation("baseUrl", "invalid_url"))
        }
        val scheme = trimmed.substring(0, schemeEnd).lowercase()
        val rest = trimmed.substring(schemeEnd + 3)
        val authority = rest.substringBefore('/')
        if (authority.isEmpty() || '@' in authority) {
            return AppResult.failure(AppError.Validation("baseUrl", "invalid_authority"))
        }
        val host = extractHost(authority).lowercase()
        if (host.isEmpty()) {
            return AppResult.failure(AppError.Validation("baseUrl", "invalid_host"))
        }
        return when (scheme) {
            "https" -> AppResult.success(trimmed)
            "http" -> if (allowLocalhostCleartext && host in LOOPBACK_HOSTS) {
                AppResult.success(trimmed)
            } else {
                AppResult.failure(AppError.Validation("baseUrl", "https_required", "cleartext HTTP rejected for $host"))
            }
            else -> AppResult.failure(AppError.Validation("baseUrl", "unsupported_scheme", scheme))
        }
    }

    private fun extractHost(authority: String): String =
        if (authority.startsWith("[")) {
            val close = authority.indexOf(']')
            if (close == -1) "" else authority.substring(0, close + 1)
        } else {
            authority.substringBefore(':')
        }
}
