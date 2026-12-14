package com.microide.feature.catalog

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

/** MI-042 follow-up: Ktor [BoardApi] parses the MI-041 backend JSON and maps errors to [CatalogUnavailableException]. */
class KtorBoardApiTest {

    private val jsonHeaders = headersOf("Content-Type", "application/json")

    private fun api(handler: MockRequestHandler): BoardApi =
        KtorBoardApi(
            HttpClient(MockEngine(handler)) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            "https://api.test/api/v1",
        )

    @Test
    fun listParsesPagedResponse() = runTest {
        val boardApi = api {
            respond(
                content = """
                    {"items":[{"fqbn":"arduino:avr:uno","name":"Arduino Uno","packageId":"arduino:avr",
                     "packageVersion":"1.8.8","uploadProtocol":"ARDUINO_STK500","options":[],
                     "uploadBaud":115200,"flashAddress":0,"features":["x"],"metadataVersion":1}],
                     "page":0,"size":20,"totalElements":2,"totalPages":1}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = jsonHeaders,
            )
        }
        val page = boardApi.list("", 0, 20)
        assertEquals(1, page.items.size)
        assertEquals(2L, page.totalElements)
        assertEquals("arduino:avr:uno", page.items[0].fqbn)
        assertEquals("ARDUINO_STK500", page.items[0].uploadProtocol)
    }

    @Test
    fun detailMapsOptions() = runTest {
        val boardApi = api {
            respond(
                content = """
                    {"fqbn":"esp32:esp32:esp32s3","name":"ESP32-S3","packageId":"esp32:esp32",
                     "packageVersion":"4.0.0","uploadProtocol":"ESPTOOL",
                     "options":[{"id":"FlashSize","label":"Flash Size","values":[{"label":"8MB","value":"8MB"}],
                      "defaultValue":"8MB","required":false}]}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = jsonHeaders,
            )
        }
        val board = boardApi.detail("esp32:esp32:esp32s3")
        assertEquals("esp32:esp32:esp32s3", board.fqbn)
        assertEquals(listOf("8MB"), board.options.first().values)
    }

    @Test
    fun packagesParsesArray() = runTest {
        val boardApi = api {
            respond(
                content = """[{"id":"esp32:esp32","name":"esp32","maintainer":"Espressif","version":"4.0.0","homepage":""}]""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders,
            )
        }
        val pkgs = boardApi.packages("esp32:esp32:esp32s3")
        assertEquals("4.0.0", pkgs.single().version)
    }

    @Test
    fun serverErrorBecomesUnavailable() = runTest {
        val boardApi = api {
            respond("boom", HttpStatusCode.InternalServerError, jsonHeaders)
        }
        val e = assertFailsWith<CatalogUnavailableException> { boardApi.list("", 0, 20) }
        assertTrue(e.message!!.contains("500"))
    }

    @Test
    fun notFoundBecomesUnavailable() = runTest {
        val boardApi = api {
            respond("""{"detail":"nope"}""", HttpStatusCode.NotFound, jsonHeaders)
        }
        assertFailsWith<CatalogUnavailableException> { boardApi.detail("arduino:avr:uno") }
    }

    @Test
    fun listSendsQueryParams() = runTest {
        var seenPath = ""
        var seenQuery = ""
        val boardApi = api { req ->
            seenPath = req.url.encodedPath
            seenQuery = req.url.parameters["q"].orEmpty()
            respond("""{"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}""", HttpStatusCode.OK, jsonHeaders)
        }
        boardApi.list("esp32", 0, 20)
        assertTrue(seenPath.endsWith("/boards"), "path was $seenPath")
        assertEquals("esp32", seenQuery)
    }
}
