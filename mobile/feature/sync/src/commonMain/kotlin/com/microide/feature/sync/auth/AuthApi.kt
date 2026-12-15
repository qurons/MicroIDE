package com.microide.feature.sync.auth

import com.microide.core.common.profile.UserProfile
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.security.AuthTokens

/** Combined JWT token pair + cloud-synced user profile returned by `/auth/register` and `/auth/login`. */
data class AuthSessionResult(
    val tokens: AuthTokens,
    val profile: UserProfile? = null,
)

/**
 * Mobile authentication API contract (MI-103): supports production registration, password login,
 * cloud profile sync, rotating refresh tokens, and token revocation.
 */
interface AuthApi {
    suspend fun login(userId: String): AppResult<AuthTokens>
    suspend fun refresh(refreshToken: String): AppResult<AuthTokens>
    suspend fun revoke(refreshToken: String): AppResult<Unit>

    suspend fun register(
        email: String,
        password: String,
        displayName: String,
        username: String,
    ): AppResult<AuthSessionResult> = AppResult.Failure(AppError.Unsupported("auth_register"))

    suspend fun loginWithPassword(
        emailOrUsername: String,
        password: String,
    ): AppResult<AuthSessionResult> = AppResult.Failure(AppError.Unsupported("auth_password_login"))

    suspend fun updateProfile(
        accessToken: String,
        profile: UserProfile,
    ): AppResult<UserProfile> = AppResult.Failure(AppError.Unsupported("auth_profile_sync"))

    suspend fun deleteAccount(accessToken: String): AppResult<Unit> =
        AppResult.Failure(AppError.Unsupported("auth_delete_account"))
}
