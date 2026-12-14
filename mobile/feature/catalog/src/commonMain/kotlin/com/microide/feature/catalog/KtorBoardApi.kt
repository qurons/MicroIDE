package com.microide.feature.catalog

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/**
 * Real [BoardApi] over the MI-041 REST endpoints (`/api/v1/boards`, `/api/v1/boards/{fqbn}`,
 * `/api/v1/boards/{fqbn}/packages`) using Ktor + kotlinx.serialization (MI-042 follow-up). Any transport or
 * non-2xx failure is translated to [CatalogUnavailableException] so [BoardRepository] falls back to the cache.
 */
class KtorBoardApi(
    private val client: HttpClient,
    private val baseUrl: String,
) : BoardApi {

    override suspend fun list(query: String, page: Int, size: Int): BoardPage = guard {
        val dto = client.get("$baseUrl/boards") {
            parameter("q", query)
            parameter("page", page)
            parameter("size", size)
        }.body<PagedBoardsDto>()
        BoardPage(dto.items.map(BoardDto::toDomain), dto.page, dto.size, dto.totalElements, dto.totalPages)
    }

    override suspend fun detail(fqbn: String): Board = guard {
        client.get("$baseUrl/boards/$fqbn").body<BoardDto>().toDomain()
    }

    override suspend fun packages(fqbn: String): List<PackageVersion> = guard {
        client.get("$baseUrl/boards/$fqbn/packages").body<List<PackageDto>>().map(PackageDto::toDomain)
    }

    private suspend fun <T> guard(block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ResponseException) {
            throw CatalogUnavailableException("catalog http ${e.response.status.value}")
        } catch (e: Exception) {
            throw CatalogUnavailableException(e.message ?: "catalog unreachable")
        }

    companion object {
        /** Production client: CIO engine, JSON negotiation, `expectSuccess` so HTTP errors surface as [ResponseException]. */
        fun create(baseUrl: String): KtorBoardApi = KtorBoardApi(httpClient(), baseUrl)
    }
}

private fun httpClient(): HttpClient = HttpClient(CIO) {
    expectSuccess = true
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
            },
        )
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 10_000
        connectTimeoutMillis = 5_000
    }
}
