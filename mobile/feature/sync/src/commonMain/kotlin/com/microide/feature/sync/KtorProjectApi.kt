package com.microide.feature.sync

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Real [ProjectApi] over the MI-140 backend REST API (`/api/v1/projects`) using Ktor + kotlinx.serialization
 * (MI-104-full / MI-141). Bearer-token authenticated. Transport / HTTP errors map to
 * [SyncUnavailableException] so the sync engine degrades to Offline.
 *
 * Uses the backend's monotonic `version` column directly (Flyway V3) and supports both create
 * (`POST /projects` when `remoteId == null`) and in-place update (`PUT /projects/{remoteId}` when
 * `remoteId != null`), followed by `POST /projects/{id}/source` whose returned [ProjectDto] supplies the
 * final post-upload version.
 */
class KtorProjectApi(
    private val client: HttpClient,
    private val baseUrl: String,
    private val token: String,
) : ProjectApi {

    override suspend fun list(): List<ProjectSnapshot> = guard {
        client.get("$baseUrl/projects") { authorize() }.body<List<ProjectDto>>().map { dto ->
            val content = runCatching {
                client.get("$baseUrl/projects/${dto.id}/source") { authorize() }.body<ByteArray>().decodeToString()
            }.getOrDefault("")
            dto.toSnapshot(content)
        }
    }

    override suspend fun push(snapshot: ProjectSnapshot, remoteId: String?): ProjectSnapshot = guard {
        val metadata = if (remoteId == null) {
            client.post("$baseUrl/projects") {
                authorize()
                contentType(ContentType.Application.Json)
                setBody(ProjectBody(snapshot.name, snapshot.boardFqbn))
            }.body<ProjectDto>()
        } else {
            client.put("$baseUrl/projects/$remoteId") {
                authorize()
                contentType(ContentType.Application.Json)
                setBody(ProjectBody(snapshot.name, snapshot.boardFqbn))
            }.body<ProjectDto>()
        }
        val afterSource = client.post("$baseUrl/projects/${metadata.id}/source") {
            authorize()
            contentType(ContentType.Application.OctetStream)
            setBody(snapshot.content.encodeToByteArray())
        }.body<ProjectDto>()
        afterSource.toSnapshot(snapshot.content)
    }

    private fun HttpRequestBuilder.authorize() = header(HttpHeaders.Authorization, "Bearer $token")

    private suspend fun <T> guard(block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            throw SyncUnavailableException("project server http ${e.response.status.value}")
        } catch (e: Exception) {
            throw SyncUnavailableException(e.message ?: "project server unreachable")
        }

    companion object {
        /** Production client: CIO engine + JSON negotiation, `expectSuccess` so HTTP errors surface. */
        fun create(baseUrl: String, token: String): KtorProjectApi =
            KtorProjectApi(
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
private data class ProjectDto(
    val id: String,
    val name: String,
    val boardFqbn: String? = null,
    val version: Long = 0L,
    val updatedAt: String? = null,
)

@Serializable
private data class ProjectBody(val name: String, val boardFqbn: String)

private fun ProjectDto.toSnapshot(content: String): ProjectSnapshot =
    ProjectSnapshot(id, name, boardFqbn.orEmpty(), content, version)
