package com.microide.feature.sync.update

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class AppUpdateCheckerTest {

    private val jsonHeaders = headersOf("Content-Type", "application/json")

    private fun checker(status: HttpStatusCode, body: String): KtorAppUpdateChecker =
        KtorAppUpdateChecker(
            HttpClient(MockEngine { respond(body, status, jsonHeaders) }) {
                expectSuccess = true
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            "https://microide.mosin.uz/api/v1",
        )

    @Test
    fun lowerThanMinVersionCodeTriggersForceUpdate() = runTest {
        val c = checker(
            HttpStatusCode.OK,
            """{"service":"microide-backend","version":"1.0.0","apiVersion":"v1","minAndroidVersionCode":3,"latestAndroidVersionCode":4,"playStoreUrl":"https://play.google.com/store/apps/details?id=uz.mosin.microide"}""",
        )
        val res = c.check(currentAndroidVersionCode = 2)
        val forced = assertIs<UpdateRequirement.ForceUpdateRequired>(res)
        assertEquals(3, forced.minVersionCode)
        assertEquals(2, forced.currentVersionCode)
    }

    @Test
    fun betweenMinAndLatestTriggersOptionalUpdate() = runTest {
        val c = checker(
            HttpStatusCode.OK,
            """{"minAndroidVersionCode":2,"latestAndroidVersionCode":5,"playStoreUrl":"https://play.google.com/store/apps/details?id=uz.mosin.microide"}""",
        )
        val res = c.check(currentAndroidVersionCode = 3)
        val opt = assertIs<UpdateRequirement.OptionalUpdate>(res)
        assertEquals(5, opt.latestVersionCode)
    }

    @Test
    fun equalOrHigherVersionIsUpToDate() = runTest {
        val c = checker(
            HttpStatusCode.OK,
            """{"minAndroidVersionCode":2,"latestAndroidVersionCode":2}""",
        )
        assertEquals(UpdateRequirement.UpToDate, c.check(currentAndroidVersionCode = 2))
    }

    @Test
    fun offlineOrServerErrorFailsOpenToUpToDate() = runTest {
        val c = checker(HttpStatusCode.ServiceUnavailable, "down")
        assertEquals(UpdateRequirement.UpToDate, c.check(currentAndroidVersionCode = 1))
    }
}
