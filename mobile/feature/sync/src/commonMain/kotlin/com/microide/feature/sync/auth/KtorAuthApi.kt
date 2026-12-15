package com.microide.feature.sync.auth

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.NetworkKind
import com.microide.core.common.security.AuthTokens
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Ktor implementation of [AuthApi] targeting `/api/v1/auth/{token,refresh,revoke}` (MI-103).
 */
class KtorAuthApi(
    private val client: HttpClient,
    private val baseUrl: String,
) : AuthApi {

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
            AppResult.Failure(AppError.Network(kind, status.value, e))
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(NetworkKind.OFFLINE, cause = e))
        }

    companion object {
        fun create(baseUrl: String): KtorAuthApi = KtorAuthApi(
            client = HttpClient(CIO) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            baseUrl = baseUrl.trimEnd('/'),
        )
    }
}

@Serializable
private data class LoginBody(val userId: String, val roles: List<String>)

@Serializable
private data class RefreshBody(val refreshToken: String)

@Serializable
private data class TokenPairDto(
    val accessToken: String,
    val refreshToken: String,
)
