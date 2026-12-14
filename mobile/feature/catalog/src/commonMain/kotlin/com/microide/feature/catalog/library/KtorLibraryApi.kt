package com.microide.feature.catalog.library

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Real Ktor [LibraryApi] targeting the MI-130 / MI-131 backend endpoints (`/api/v1/libraries` and
 * `/api/v1/libraries/resolve`). Maps HTTP 409 conflicts to [LibraryResolveConflictException] and transport /
 * server errors to [LibraryApiUnavailableException] so offline cache fallback activates cleanly.
 */
class KtorLibraryApi(
    private val client: HttpClient,
    private val baseUrl: String,
) : LibraryApi {

    override suspend fun search(query: String): List<LibraryItem> = guard {
        client.get("$baseUrl/libraries") {
            if (query.isNotBlank()) parameter("q", query)
        }.body<LibraryPageWire>().items.map { it.toDomain() }
    }

    override suspend fun resolve(dependencies: List<LibraryDependencyRequest>): DependencyLockfile = guard {
        val body = ResolveBody(dependencies.map { DependencyWire(it.libraryId, it.constraint) })
        client.post("$baseUrl/libraries/resolve") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body<LockfileWire>().toDomain()
    }

    private suspend fun <T> guard(block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.Conflict || e.response.status == HttpStatusCode.BadRequest) {
                val detail = runCatching {
                    val text = e.response.bodyAsText()
                    LENIENT_JSON.decodeFromString<ProblemWire>(text).detail
                }.getOrNull()
                throw LibraryResolveConflictException(detail ?: "Dependency conflict (HTTP ${e.response.status.value})")
            }
            throw LibraryApiUnavailableException("library server http ${e.response.status.value}")
        } catch (e: ResponseException) {
            throw LibraryApiUnavailableException("library server http ${e.response.status.value}")
        } catch (e: Exception) {
            throw LibraryApiUnavailableException(e.message ?: "library server unreachable")
        }

    companion object {
        private val LENIENT_JSON = Json { ignoreUnknownKeys = true }

        fun create(baseUrl: String): KtorLibraryApi =
            KtorLibraryApi(
                HttpClient(CIO) {
                    expectSuccess = true
                    install(ContentNegotiation) { json(LENIENT_JSON) }
                },
                baseUrl,
            )
    }
}

@Serializable
private data class LibraryPageWire(val items: List<LibraryWire> = emptyList())

@Serializable
private data class LibrarySourceWire(val name: String = "", val url: String = "")

@Serializable
private data class LibraryWire(
    val id: String,
    val name: String,
    val author: String = "",
    val summary: String = "",
    val license: String = "UNKNOWN",
    val source: LibrarySourceWire = LibrarySourceWire(),
    val untrusted: Boolean = false,
    val latestVersion: String = "",
) {
    fun toDomain() = LibraryItem(id, name, author, summary, license, source.name, untrusted, latestVersion)
}

@Serializable
private data class DependencyWire(val libraryId: String, val constraint: String)

@Serializable
private data class ResolveBody(val dependencies: List<DependencyWire>)

@Serializable
private data class LockedWire(
    val libraryId: String,
    val version: String,
    val sha256: String,
    val sourceName: String = "",
    val untrusted: Boolean = false,
) {
    fun toDomain() = LockedDependency(libraryId, version, sha256, sourceName, untrusted)
}

@Serializable
private data class LockfileWire(
    val schemaVersion: Int = 1,
    val contentSha256: String = "",
    val packages: List<LockedWire> = emptyList(),
) {
    fun toDomain() = DependencyLockfile(schemaVersion, contentSha256, packages.map { it.toDomain() })
}

@Serializable
private data class ProblemWire(val detail: String? = null)
