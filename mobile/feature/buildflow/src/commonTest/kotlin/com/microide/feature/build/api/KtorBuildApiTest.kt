package com.microide.feature.build.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** MI-118 / MI-115: KtorBuildApi maps the MI-114/MI-115 backend Build REST + SSE endpoints and auth headers. */
class KtorBuildApiTest {

    private val jsonHeaders = headersOf("Content-Type", "application/json")
    private val sseHeaders = headersOf("Content-Type", "text/event-stream")
    private val binHeaders = headersOf("Content-Type", "application/octet-stream")
    private val seen = mutableListOf<Triple<String, String, Map<String, String>>>()

    private fun api(handler: MockRequestHandler): KtorBuildApi =
        KtorBuildApi(
            HttpClient(MockEngine { req ->
                seen += Triple(
                    req.method.value,
                    req.url.encodedPath,
                    req.headers.entries().associate { it.key to it.value.joinToString(",") },
                )
                handler(req)
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            "https://api.test/api/v1",
            "jwt-abc",
        )

    @Test
    fun createSendsBearerIdempotencyKeyAndLockedDependencies() = runTest {
        var sentBody = ""
        val buildApi = api { req ->
            sentBody = (req.body as? TextContent)?.text ?: ""
            respond(
                """{"id":"b-1","ownerId":"alice","boardFqbn":"esp32:esp32:esp32s3","sourceRef":"proj/main.ino","status":"QUEUED"}""",
                HttpStatusCode.Created,
                jsonHeaders,
            )
        }
        val created = buildApi.create(
            "esp32:esp32:esp32s3",
            "proj/main.ino",
            "idem-1",
            listOf(BuildLockedDependency("arduinojson", "7.2.0", "sha-720")),
        )
        assertEquals("b-1", created.id)
        assertEquals("QUEUED", created.status)
        assertEquals("POST", seen.single().first)
        assertTrue(seen.single().second.endsWith("/api/v1/builds"))
        assertEquals("Bearer jwt-abc", seen.single().third["Authorization"])
        assertEquals("idem-1", seen.single().third["Idempotency-Key"])
        assertTrue(sentBody.contains("arduinojson") && sentBody.contains("7.2.0"), sentBody)
    }

    @Test
    fun statusLogsCancelAndArtifactDownloadRoundTrip() = runTest {
        val firmware = byteArrayOf(0xE9.toByte(), 0x01, 0x02, 0x03)
        val buildApi = api { req ->
            when {
                req.url.encodedPath.endsWith("/builds/b-1") -> respond(
                    """{"id":"b-1","status":"SUCCEEDED","error":null}""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/builds/b-1/logs") -> respond(
                    """[{"seq":0,"level":"INFO","message":"build queued"},{"seq":1,"level":"INFO","message":"done"}]""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/builds/b-1/cancel") -> respond(
                    """{"id":"b-1","status":"CANCELLED"}""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/builds/b-1/artifact/download") -> respond(
                    firmware, HttpStatusCode.OK, binHeaders,
                )
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        assertEquals("SUCCEEDED", buildApi.status("b-1").status)
        assertEquals(listOf("build queued", "done"), buildApi.logs("b-1").map { it.message })
        buildApi.cancel("b-1")
        assertContentEquals(firmware, buildApi.downloadArtifact("b-1"))
    }

    @Test
    fun logsSinceUsesSseEndpointWithLastEventIdAndDeduplicates() = runTest {
        val buildApi = api {
            respond(
                "id:0\ndata:build queued\n\nid:1\ndata:compiling\n\nid:2\ndata:linking\n\n",
                HttpStatusCode.OK,
                sseHeaders,
            )
        }
        val resumed = buildApi.logsSince("b-1", lastEventId = 0L)
        assertEquals(listOf(1L, 2L), resumed.map { it.seq })
        assertEquals(listOf("compiling", "linking"), resumed.map { it.message })
        assertEquals("0", seen.single().third["Last-Event-ID"])
        assertTrue(seen.single().second.endsWith("/builds/b-1/logs/stream"))
    }

    @Test
    fun uploadSourcePostsZipArchiveToSourcesEndpoint() = runTest {
        val zip = WorkspaceZipPacker.pack(mapOf("src/main.ino" to "void setup(){}\nvoid loop(){}\n"))
        val buildApi = api {
            respond(
                """{"sourceRef":"sources/abc123.zip","sizeBytes":${zip.size},"sha256":"deadbeef"}""",
                HttpStatusCode.Created,
                jsonHeaders,
            )
        }
        val snap = buildApi.uploadSource(zip)
        assertEquals("sources/abc123.zip", snap.sourceRef)
        assertEquals("POST", seen.single().first)
        assertTrue(seen.single().second.endsWith("/api/v1/builds/sources"))
        assertEquals("Bearer jwt-abc", seen.single().third["Authorization"])
    }

    @Test
    fun downloadArtifactVerifiesSha256HeaderAndRejectsCorruption() = runTest {
        val firmware = byteArrayOf(0xE9.toByte(), 0x01, 0x02, 0x03)
        val validSha = Sha256Digest.hex(firmware)

        val okApi = api {
            respond(
                firmware,
                HttpStatusCode.OK,
                headersOf("Content-Type" to listOf("application/octet-stream"), "X-Checksum-Sha256" to listOf(validSha)),
            )
        }
        assertContentEquals(firmware, okApi.downloadArtifact("b-1"))

        val tamperedApi = api {
            respond(
                firmware,
                HttpStatusCode.OK,
                headersOf("Content-Type" to listOf("application/octet-stream"), "X-Checksum-Sha256" to listOf("0".repeat(64))),
            )
        }
        val err = assertFailsWith<BuildApiHttpException> { tamperedApi.downloadArtifact("b-1") }
        assertEquals(502, err.statusCode)
    }

    @Test
    fun httpErrorMapsToTypedBuildApiHttpException() = runTest {
        val buildApi = api { respond("unauthorized", HttpStatusCode.Unauthorized, jsonHeaders) }
        val err = assertFailsWith<BuildApiHttpException> { buildApi.status("b-1") }
        assertEquals(401, err.statusCode)
    }
}
