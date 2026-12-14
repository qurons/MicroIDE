package com.microide.feature.catalog.library

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** MI-132: KtorLibraryApi maps MI-130/MI-131 endpoints, untrusted flags, lockfiles, and 409 conflict Problem Details. */
class KtorLibraryApiTest {

    private val jsonHeaders = headersOf("Content-Type", "application/json")

    private fun api(handler: MockRequestHandler): KtorLibraryApi =
        KtorLibraryApi(
            HttpClient(MockEngine { req -> handler(req) }) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            "https://api.test/api/v1",
        )

    @Test
    fun searchMapsLibraryFieldsIncludingUntrustedFlag() = runTest {
        val libApi = api {
            respond(
                """{"items":[{"id":"custom","name":"Custom","author":"Dev","summary":"Sensor","license":"MIT","source":{"name":"ThirdParty","url":"https://x.test"},"untrusted":true,"latestVersion":"1.0.0"}]}""",
                HttpStatusCode.OK, jsonHeaders,
            )
        }
        val items = libApi.search("custom")
        assertEquals(1, items.size)
        assertEquals("custom", items[0].id)
        assertEquals("1.0.0", items[0].latestVersion)
        assertEquals("ThirdParty", items[0].sourceName)
        assertTrue(items[0].untrusted)
    }

    @Test
    fun resolveReturnsLockfileAndMaps409ToConflictException() = runTest {
        val okApi = api {
            respond(
                """{"schemaVersion":1,"contentSha256":"abc123","packages":[{"libraryId":"arduinojson","version":"7.2.0","sha256":"sha720","sourceName":"Arduino Library Registry","untrusted":false}]}""",
                HttpStatusCode.OK, jsonHeaders,
            )
        }
        val lock = okApi.resolve(listOf(LibraryDependencyRequest("arduinojson", "^7.0.0")))
        assertEquals("abc123", lock.contentSha256)
        assertEquals("7.2.0", lock.packages.single().version)

        val conflictApi = api {
            respond(
                """{"type":"urn:microide:problem:library.conflict","title":"Dependency Conflict","status":409,"detail":"No version of 'arduinojson' satisfies all constraints"}""",
                HttpStatusCode.Conflict, jsonHeaders,
            )
        }
        val ex = assertFailsWith<LibraryResolveConflictException> {
            conflictApi.resolve(listOf(LibraryDependencyRequest("arduinojson", "^6.0.0")))
        }
        assertTrue(ex.message!!.contains("arduinojson"))
    }
}
