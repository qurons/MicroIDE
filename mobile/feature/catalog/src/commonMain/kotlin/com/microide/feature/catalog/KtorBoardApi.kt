package com.microide.feature.catalog

import com.microide.core.common.network.createMicroIdeHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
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

    private val cleanBase = baseUrl.trimEnd('/')

    override suspend fun list(query: String, page: Int, size: Int): BoardPage = guard {
        val dto = client.get("$cleanBase/boards") {
            parameter("q", query)
            parameter("page", page)
            parameter("size", size)
        }.body<PagedBoardsDto>()
        BoardPage(dto.items.map(BoardDto::toDomain), dto.page, dto.size, dto.totalElements, dto.totalPages)
    }

    override suspend fun detail(fqbn: String): Board = guard {
        client.get("$cleanBase/boards/$fqbn").body<BoardDto>().toDomain()
    }

    override suspend fun packages(fqbn: String): List<PackageVersion> = guard {
        client.get("$cleanBase/boards/$fqbn/packages").body<List<PackageDto>>().map(PackageDto::toDomain)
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
        /** Production client: platform-native TLS 1.3 engine (OkHttp on Android, Darwin on iOS). */
        fun create(baseUrl: String): KtorBoardApi =
            KtorBoardApi(createMicroIdeHttpClient(connectTimeoutMs = 10_000L, requestTimeoutMs = 20_000L), baseUrl.trimEnd('/'))
    }
}
