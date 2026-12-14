package com.microide.feature.build.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Real [BuildApi] over the MI-114 / MI-115 backend Build REST + SSE API (`/api/v1/builds`) using Ktor +
 * kotlinx.serialization (MI-118). Bearer-token authenticated (MI-103).
 *
 * Transport / HTTP errors map to [BuildApiUnavailableException] so [com.microide.feature.build.workflow.BuildWorkflow]
 * degrades cleanly to [com.microide.feature.build.workflow.BuildWorkflowState.Offline].
 */
class KtorBuildApi(
    private val client: HttpClient,
    private val baseUrl: String,
    private val token: String,
) : BuildApi {

    override suspend fun create(
        boardFqbn: String,
        sourceRef: String,
        idempotencyKey: String?,
        lockedDependencies: List<BuildLockedDependency>,
    ): BuildDto = guard {
        client.post("$baseUrl/builds") {
            authorize()
            if (!idempotencyKey.isNullOrBlank()) {
                header("Idempotency-Key", idempotencyKey)
            }
            contentType(ContentType.Application.Json)
            setBody(
                CreateBuildBody(
                    boardFqbn = boardFqbn,
                    sourceRef = sourceRef,
                    lockedDependencies = lockedDependencies.map { LockedDependencyWire(it.libraryId, it.version, it.sha256) },
                ),
            )
        }.body<BuildJobWire>().toDto()
    }

    override suspend fun status(buildId: String): BuildDto = guard {
        client.get("$baseUrl/builds/$buildId") {
            authorize()
        }.body<BuildJobWire>().toDto()
    }

    override suspend fun logs(buildId: String): List<BuildLogDto> = guard {
        client.get("$baseUrl/builds/$buildId/logs") {
            authorize()
        }.body<List<BuildLogWire>>().map { it.toDto() }
    }

    /**
     * Streams incremental build logs from the MI-115 SSE endpoint (`GET /builds/{id}/logs/stream`) using
     * `Last-Event-ID` for gapless resume and [SseEventParser] for client-side duplicate suppression.
     */
    override suspend fun logsSince(buildId: String, lastEventId: Long?): List<BuildLogDto> = guard {
        val text = client.get("$baseUrl/builds/$buildId/logs/stream") {
            authorize()
            header(HttpHeaders.Accept, ContentType.Text.EventStream.toString())
            if (lastEventId != null) {
                header("Last-Event-ID", lastEventId.toString())
            }
        }.bodyAsText()
        SseEventParser.parse(text, afterSeq = lastEventId)
    }

    override suspend fun cancel(buildId: String): Unit = guard {
        client.post("$baseUrl/builds/$buildId/cancel") {
            authorize()
        }
    }

    override suspend fun downloadArtifact(buildId: String): ByteArray = guard {
        client.get("$baseUrl/builds/$buildId/artifact/download") {
            authorize()
        }.body<ByteArray>()
    }

    private fun HttpRequestBuilder.authorize() = header(HttpHeaders.Authorization, "Bearer $token")

    private suspend fun <T> guard(block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            throw BuildApiUnavailableException("build server http ${e.response.status.value}")
        } catch (e: Exception) {
            throw BuildApiUnavailableException(e.message ?: "build server unreachable")
        }

    companion object {
        /** Production client: CIO engine + JSON negotiation with `expectSuccess` so HTTP errors surface. */
        fun create(baseUrl: String, token: String): KtorBuildApi =
            KtorBuildApi(
                HttpClient(CIO) {
                    expectSuccess = true
                    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
                },
                baseUrl,
                token,
            )
    }
}

@Serializable
private data class LockedDependencyWire(val libraryId: String, val version: String, val sha256: String)

@Serializable
private data class CreateBuildBody(
    val boardFqbn: String,
    val sourceRef: String,
    val lockedDependencies: List<LockedDependencyWire> = emptyList(),
)

@Serializable
private data class BuildJobWire(
    val id: String,
    val status: String,
    val error: String? = null,
) {
    fun toDto(): BuildDto = BuildDto(id = id, status = status, error = error)
}

@Serializable
private data class BuildLogWire(
    val seq: Long,
    val level: String = "INFO",
    val message: String,
) {
    fun toDto(): BuildLogDto = BuildLogDto(seq = seq, level = level, message = message)
}
