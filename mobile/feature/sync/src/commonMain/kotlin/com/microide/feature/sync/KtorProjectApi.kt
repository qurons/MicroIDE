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
 * (MI-104-full). Bearer-token authenticated. Transport / HTTP errors map to [SyncUnavailableException] so the
 * sync engine degrades to Offline.
 *
 * PoC mapping caveats (flagged for the full MI-141 transport ticket): the server assigns UUID ids, so [push]
 * returns the server id; and the backend exposes no monotonic version column, so [ProjectSnapshot.version] is
 * derived from `updatedAt` (a change-detection proxy). Content is stored as a separate source object, fetched
 * per project in [list].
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

    override suspend fun push(snapshot: ProjectSnapshot): ProjectSnapshot = guard {
        val created = client.post("$baseUrl/projects") {
            authorize()
            contentType(ContentType.Application.Json)
            setBody(ProjectBody(snapshot.name, snapshot.boardFqbn))
        }.body<ProjectDto>()
        client.post("$baseUrl/projects/${created.id}/source") {
            authorize()
            contentType(ContentType.Application.OctetStream)
            setBody(snapshot.content.encodeToByteArray())
        }
        created.toSnapshot(snapshot.content)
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
    val boardFqbn: String = "",
    val updatedAt: String = "",
)

@Serializable
private data class ProjectBody(val name: String, val boardFqbn: String)

private fun ProjectDto.toSnapshot(content: String): ProjectSnapshot =
    ProjectSnapshot(id, name, boardFqbn, content, updatedAt.hashCode().toLong())
