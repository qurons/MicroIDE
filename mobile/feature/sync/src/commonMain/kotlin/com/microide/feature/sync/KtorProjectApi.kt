package com.microide.feature.sync

import com.microide.core.common.network.createMicroIdeHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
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
import kotlinx.serialization.Serializable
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
            val rawBytes = runCatching {
                client.get("$baseUrl/projects/${dto.id}/source") { authorize() }.body<ByteArray>()
            }.getOrDefault(ByteArray(0))
            if (SyncZipCodec.isZip(rawBytes)) {
                val decoded = runCatching { SyncZipCodec.decode(rawBytes) }.getOrDefault(emptyMap())
                val primary = decoded.entries.firstOrNull { it.key.endsWith(".ino") }?.value
                    ?: decoded.values.firstOrNull()
                    ?: ""
                dto.toSnapshot(primary, decoded)
            } else {
                dto.toSnapshot(rawBytes.decodeToString(), emptyMap())
            }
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
        val useZip = snapshot.files.isNotEmpty()
        val payloadBytes = if (useZip) SyncZipCodec.encode(snapshot.files) else snapshot.content.encodeToByteArray()
        val afterSource = client.post("$baseUrl/projects/${metadata.id}/source") {
            authorize()
            contentType(if (useZip) ContentType.Application.Zip else ContentType.Application.OctetStream)
            setBody(payloadBytes)
        }.body<ProjectDto>()
        afterSource.toSnapshot(snapshot.content, snapshot.files)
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
        /** Production client: platform-native TLS 1.3 engine (OkHttp on Android, Darwin on iOS). */
        fun create(baseUrl: String, token: String): KtorProjectApi =
            KtorProjectApi(
                createMicroIdeHttpClient(),
                baseUrl.trimEnd('/'),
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

private fun ProjectDto.toSnapshot(content: String, files: Map<String, String> = emptyMap()): ProjectSnapshot =
    ProjectSnapshot(id, name, boardFqbn.orEmpty(), content, version, files)
