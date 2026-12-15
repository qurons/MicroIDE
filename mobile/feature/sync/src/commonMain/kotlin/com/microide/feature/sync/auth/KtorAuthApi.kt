package com.microide.feature.sync.auth

import com.microide.core.common.network.createMicroIdeHttpClient
import com.microide.core.common.profile.UserProfile
import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.NetworkKind
import com.microide.core.common.security.AuthTokens
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Ktor implementation of [AuthApi] targeting `/api/v1/auth/{register,login,profile,token,refresh,revoke}` (MI-103).
 */
class KtorAuthApi(
    private val client: HttpClient,
    private val baseUrl: String,
) : AuthApi {

    override suspend fun register(
        email: String,
        password: String,
        displayName: String,
        username: String,
    ): AppResult<AuthSessionResult> = guard {
        val dto = client.post("$baseUrl/auth/register") {
            contentType(ContentType.Application.Json)
            setBody(
                RegisterBody(
                    email = email,
                    password = password,
                    displayName = displayName,
                    username = username,
                ),
            )
        }.body<AuthResponseDto>()
        dto.toSessionResult()
    }

    override suspend fun loginWithPassword(
        emailOrUsername: String,
        password: String,
    ): AppResult<AuthSessionResult> = guard {
        val dto = client.post("$baseUrl/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(PasswordLoginBody(emailOrUsername = emailOrUsername, password = password))
        }.body<AuthResponseDto>()
        dto.toSessionResult()
    }

    override suspend fun updateProfile(
        accessToken: String,
        profile: UserProfile,
    ): AppResult<UserProfile> = guard {
        val dto = client.put("$baseUrl/auth/profile") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            contentType(ContentType.Application.Json)
            setBody(
                UpdateProfileBody(
                    displayName = profile.displayName,
                    username = profile.username,
                    roleTitle = profile.role,
                    organization = profile.organization,
                    avatarColorIndex = profile.avatarColorIndex,
                ),
            )
        }.body<ProfileDto>()
        dto.toDomain()
    }

    override suspend fun deleteAccount(accessToken: String): AppResult<Unit> = guard {
        client.delete("$baseUrl/auth/account") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
        }
        return@guard Unit
    }

    override suspend fun login(userId: String): AppResult<AuthTokens> = guard {
        val dto = client.post("$baseUrl/auth/token") {
            contentType(ContentType.Application.Json)
            setBody(LoginBody(userId = userId, roles = listOf("USER")))
        }.body<TokenPairDto>()
        AuthTokens(accessToken = dto.accessToken, refreshToken = dto.refreshToken)
    }

    override suspend fun refresh(refreshToken: String): AppResult<AuthTokens> = guard {
        val dto = client.post("$baseUrl/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshBody(refreshToken = refreshToken))
        }.body<TokenPairDto>()
        AuthTokens(accessToken = dto.accessToken, refreshToken = dto.refreshToken)
    }

    override suspend fun revoke(refreshToken: String): AppResult<Unit> = guard {
        client.post("$baseUrl/auth/revoke") {
            contentType(ContentType.Application.Json)
            setBody(RefreshBody(refreshToken = refreshToken))
        }
        return@guard Unit
    }

    private suspend fun <T> guard(block: suspend () -> T): AppResult<T> =
        try {
            AppResult.Success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            val status = e.response.status
            val kind = when (status) {
                HttpStatusCode.Unauthorized -> NetworkKind.UNAUTHORIZED
                HttpStatusCode.Forbidden -> NetworkKind.FORBIDDEN
                else -> if (status.value >= 500) NetworkKind.SERVER else NetworkKind.CLIENT
            }
            val serverDetail = runCatching {
                LENIENT_JSON.decodeFromString<AuthProblemDto>(e.response.bodyAsText()).detail
            }.getOrNull()?.takeIf { it.isNotBlank() }
            AppResult.Failure(AppError.Network(kind, status.value, e, serverDetail))
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(NetworkKind.OFFLINE, cause = e, detail = e.message))
        }

    companion object {
        private val LENIENT_JSON = Json { ignoreUnknownKeys = true }

        fun create(baseUrl: String): KtorAuthApi = KtorAuthApi(
            client = createMicroIdeHttpClient(),
            baseUrl = baseUrl.trimEnd('/'),
        )
    }
}

@Serializable
private data class AuthProblemDto(val detail: String? = null)

@Serializable
private data class LoginBody(val userId: String, val roles: List<String>)

@Serializable
private data class RegisterBody(
    val email: String,
    val password: String,
    val displayName: String,
    val username: String,
)

@Serializable
private data class PasswordLoginBody(
    val emailOrUsername: String,
    val password: String,
)

@Serializable
private data class UpdateProfileBody(
    val displayName: String,
    val username: String,
    val roleTitle: String,
    val organization: String,
    val avatarColorIndex: Int,
)

@Serializable
private data class RefreshBody(val refreshToken: String)

@Serializable
private data class TokenPairDto(
    val accessToken: String,
    val refreshToken: String,
)

@Serializable
private data class ProfileDto(
    val id: String = "",
    val email: String = "",
    val username: String = "",
    val displayName: String = "",
    val roleTitle: String = "Hardware & Firmware Engineer",
    val organization: String = "MicroIDE Lab",
    val avatarColorIndex: Int = 0,
) {
    fun toDomain(): UserProfile = UserProfile(
        displayName = displayName.ifBlank { "Embedded Developer" },
        username = username.ifBlank { "microide_dev" },
        email = email,
        role = roleTitle.ifBlank { "Hardware & Firmware Engineer" },
        organization = organization.ifBlank { "MicroIDE Lab" },
        avatarColorIndex = avatarColorIndex.coerceIn(0, 4),
    )
}

@Serializable
private data class AuthResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val profile: ProfileDto? = null,
) {
    fun toSessionResult(): AuthSessionResult = AuthSessionResult(
        tokens = AuthTokens(accessToken = accessToken, refreshToken = refreshToken),
        profile = profile?.toDomain(),
    )
}
