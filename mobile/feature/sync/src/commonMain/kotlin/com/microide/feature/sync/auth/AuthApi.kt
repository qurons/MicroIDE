package com.microide.feature.sync.auth

import com.microide.core.common.result.AppResult
import com.microide.core.common.security.AuthTokens

/**
 * Mobile authentication API contract (MI-103): exchanges identity for short-lived JWT access + rotating
 * refresh tokens, refreshes expiring sessions, and revokes tokens on sign-out.
 */
interface AuthApi {
    suspend fun login(userId: String): AppResult<AuthTokens>
    suspend fun refresh(refreshToken: String): AppResult<AuthTokens>
    suspend fun revoke(refreshToken: String): AppResult<Unit>
}
