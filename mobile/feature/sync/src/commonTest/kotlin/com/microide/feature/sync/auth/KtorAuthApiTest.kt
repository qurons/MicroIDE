package com.microide.feature.sync.auth

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.NetworkKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class KtorAuthApiTest {

    private fun clientWith(handler: suspend (String) -> Pair<HttpStatusCode, String>): HttpClient =
        HttpClient(MockEngine { req ->
            val (status, body) = handler(req.url.encodedPath)
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }

    @Test
    fun `login refresh and revoke round-trip against auth endpoints`() = runTest {
        val api = KtorAuthApi(
            client = clientWith { path ->
                when {
                    path.endsWith("/auth/token") ->
                        HttpStatusCode.OK to """{"accessToken":"jwt-a1","refreshToken":"ref-1"}"""
                    path.endsWith("/auth/refresh") ->
                        HttpStatusCode.OK to """{"accessToken":"jwt-a2","refreshToken":"ref-2"}"""
                    path.endsWith("/auth/revoke") ->
                        HttpStatusCode.NoContent to ""
                    else -> HttpStatusCode.NotFound to "{}"
                }
            },
            baseUrl = "https://api.microide.dev/api/v1",
        )

        val login = assertIs<AppResult.Success<*>>(api.login("alice"))
        assertEquals("jwt-a1", (login.value as com.microide.core.common.security.AuthTokens).accessToken)

        val refreshed = assertIs<AppResult.Success<*>>(api.refresh("ref-1"))
        assertEquals("ref-2", (refreshed.value as com.microide.core.common.security.AuthTokens).refreshToken)

        assertIs<AppResult.Success<Unit>>(api.revoke("ref-2"))
    }

    @Test
    fun `unauthorized refresh maps to AppError Network UNAUTHORIZED`() = runTest {
        val api = KtorAuthApi(
            client = clientWith { HttpStatusCode.Unauthorized to """{"detail":"revoked"}""" },
            baseUrl = "https://api.microide.dev/api/v1",
        )
        val result = assertIs<AppResult.Failure>(api.refresh("expired"))
        val err = assertIs<AppError.Network>(result.error)
        assertEquals(NetworkKind.UNAUTHORIZED, err.kind)
    }
}
