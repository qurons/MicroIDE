package com.microide.feature.sync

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

/** MI-104-full: Ktor [ProjectApi] maps the MI-140 backend project endpoints and degrades to offline on errors. */
class KtorProjectApiTest {

    private val jsonHeaders = headersOf("Content-Type", "application/json")
    private val seen = mutableListOf<Pair<String, String>>() // method + path

    private fun api(handler: MockRequestHandler): ProjectApi =
        KtorProjectApi(
            HttpClient(MockEngine { req ->
                seen += req.method.value to req.url.encodedPath
                handler(req)
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            "https://api.test/api/v1",
            "tok123",
        )

    @Test
    fun listFetchesProjectsAndSourceContent() = runTest {
        val projectApi = api { req ->
            when {
                req.url.encodedPath.endsWith("/projects") -> respond(
                    """[{"id":"11111111-1111-1111-1111-111111111111","name":"Blink","boardFqbn":"arduino:avr:uno","version":4,"updatedAt":"2026-01-01T00:00:00Z"}]""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/source") -> respond(
                    "void setup(){}".toByteArray(), HttpStatusCode.OK, headersOf("Content-Type", "application/octet-stream"),
                )
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val projects = projectApi.list()
        assertEquals(1, projects.size)
        assertEquals("Blink", projects[0].name)
        assertEquals("void setup(){}", projects[0].content)
        assertEquals("arduino:avr:uno", projects[0].boardFqbn)
        assertEquals(4L, projects[0].version)
    }

    @Test
    fun pushWithoutRemoteIdCreatesProjectThenUploadsSource() = runTest {
        val projectApi = api { req ->
            when {
                req.url.encodedPath.endsWith("/projects") -> respond(
                    """{"id":"22222222-2222-2222-2222-222222222222","name":"P","boardFqbn":"esp32:esp32:esp32s3","version":1,"updatedAt":"2026-02-02T00:00:00Z"}""",
                    HttpStatusCode.Created, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/source") -> respond(
                    """{"id":"22222222-2222-2222-2222-222222222222","name":"P","boardFqbn":"esp32:esp32:esp32s3","version":2,"updatedAt":"2026-02-02T00:00:01Z"}""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val pushed = projectApi.push(ProjectSnapshot("local-1", "P", "esp32:esp32:esp32s3", "int main(){}", 0))
        assertEquals("22222222-2222-2222-2222-222222222222", pushed.id) // server-assigned id
        assertEquals("int main(){}", pushed.content)
        assertEquals(2L, pushed.version) // post-source-upload monotonic version
        assertTrue(seen.any { it.first == "POST" && it.second.endsWith("/projects") })
        assertTrue(seen.any { it.first == "POST" && it.second.endsWith("/22222222-2222-2222-2222-222222222222/source") })
    }

    @Test
    fun pushWithRemoteIdUpdatesProjectInPlaceThenUploadsSource() = runTest {
        val uuid = "33333333-3333-3333-3333-333333333333"
        val projectApi = api { req ->
            when {
                req.url.encodedPath.endsWith("/projects/$uuid") -> respond(
                    """{"id":"$uuid","name":"P2","boardFqbn":"arduino:avr:uno","version":3,"updatedAt":"2026-02-02T00:00:02Z"}""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/projects/$uuid/source") -> respond(
                    """{"id":"$uuid","name":"P2","boardFqbn":"arduino:avr:uno","version":4,"updatedAt":"2026-02-02T00:00:03Z"}""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val pushed = projectApi.push(
            ProjectSnapshot("local-1", "P2", "arduino:avr:uno", "void loop(){}", 2),
            remoteId = uuid,
        )
        assertEquals(uuid, pushed.id)
        assertEquals(4L, pushed.version)
        assertTrue(seen.any { it.first == "PUT" && it.second.endsWith("/projects/$uuid") })
        assertTrue(seen.any { it.first == "POST" && it.second.endsWith("/projects/$uuid/source") })
    }

    @Test
    fun serverErrorBecomesOffline() = runTest {
        val projectApi = api { respond("boom", HttpStatusCode.InternalServerError, jsonHeaders) }
        assertFailsWith<SyncUnavailableException> { projectApi.list() }
    }

    @Test
    fun bearerTokenIsSent() = runTest {
        var authHeader: String? = null
        val projectApi = KtorProjectApi(
            HttpClient(MockEngine { req ->
                authHeader = req.headers["Authorization"]
                respond("[]", HttpStatusCode.OK, jsonHeaders)
            }) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            "https://api.test/api/v1",
            "tok123",
        )
        projectApi.list()
        assertEquals("Bearer tok123", authHeader)
    }

    @Test
    fun listHandlesNullBoardFqbnFromBackend() = runTest {
        val projectApi = api { req ->
            when {
                req.url.encodedPath.endsWith("/projects") -> respond(
                    """[{"id":"44444444-4444-4444-4444-444444444444","name":"Draft","boardFqbn":null,"version":1,"updatedAt":"2026-01-01T00:00:00Z"}]""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.url.encodedPath.endsWith("/source") -> respond("", HttpStatusCode.NotFound)
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val projects = projectApi.list()
        assertEquals(1, projects.size)
        assertEquals("", projects[0].boardFqbn)
        assertEquals("", projects[0].content)
        assertEquals(1L, projects[0].version)
    }

    @Test
    fun multiFileProjectRoundTripsAsZipArchive() = runTest {
        val uuid = "55555555-5555-5555-5555-555555555555"
        var uploadedZip = ByteArray(0)
        val files = mapOf(
            "src/main.ino" to "#include \"drivers/pins.h\"\nvoid setup(){}\nvoid loop(){}\n",
            "src/drivers/pins.h" to "#define LED_PIN 48\n",
            "microide.json" to "{\"schemaVersion\":1}\n",
        )
        val projectApi = api { req ->
            when {
                req.method.value == "POST" && req.url.encodedPath.endsWith("/projects") -> respond(
                    """{"id":"$uuid","name":"Multi","boardFqbn":"esp32:esp32:esp32s3","version":1}""",
                    HttpStatusCode.Created, jsonHeaders,
                )
                req.method.value == "POST" && req.url.encodedPath.endsWith("/source") -> {
                    uploadedZip = (req.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes()
                    respond(
                        """{"id":"$uuid","name":"Multi","boardFqbn":"esp32:esp32:esp32s3","version":2}""",
                        HttpStatusCode.OK, jsonHeaders,
                    )
                }
                req.method.value == "GET" && req.url.encodedPath.endsWith("/projects") -> respond(
                    """[{"id":"$uuid","name":"Multi","boardFqbn":"esp32:esp32:esp32s3","version":2}]""",
                    HttpStatusCode.OK, jsonHeaders,
                )
                req.method.value == "GET" && req.url.encodedPath.endsWith("/source") -> respond(
                    uploadedZip, HttpStatusCode.OK, headersOf("Content-Type", "application/zip"),
                )
                else -> respond("", HttpStatusCode.NotFound)
            }
        }

        val pushed = projectApi.push(
            ProjectSnapshot("local-multi", "Multi", "esp32:esp32:esp32s3", files["src/main.ino"]!!, 0, files),
        )
        assertEquals(2L, pushed.version)
        assertTrue(SyncZipCodec.isZip(uploadedZip), "Multi-file project must upload as ZIP")

        val listed = projectApi.list().single()
        assertEquals(files, listed.files)
        assertEquals(files["src/main.ino"], listed.content)
    }
}
