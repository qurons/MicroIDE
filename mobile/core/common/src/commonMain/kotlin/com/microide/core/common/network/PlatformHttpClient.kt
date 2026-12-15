package com.microide.core.common.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Creates a platform-native Ktor [HttpClient] (`OkHttp` on Android, `Darwin`/`NSURLSession` on iOS) so
 * TLS 1.3, ECDSA certificates (e.g. Let's Encrypt), OS trust stores, and Android `network_security_config.xml`
 * work reliably without reflection or ServiceLoader lookups under R8.
 */
expect fun createPlatformHttpClient(configure: HttpClientConfig<*>.() -> Unit = {}): HttpClient

/** Shared production HTTP client configured with lenient JSON, `expectSuccess = true`, and safe timeouts. */
fun createMicroIdeHttpClient(
    connectTimeoutMs: Long = 15_000L,
    requestTimeoutMs: Long = 60_000L,
    socketTimeoutMs: Long = 60_000L,
): HttpClient = createPlatformHttpClient {
    expectSuccess = true
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        connectTimeoutMillis = connectTimeoutMs
        requestTimeoutMillis = requestTimeoutMs
        socketTimeoutMillis = socketTimeoutMs
    }
}
