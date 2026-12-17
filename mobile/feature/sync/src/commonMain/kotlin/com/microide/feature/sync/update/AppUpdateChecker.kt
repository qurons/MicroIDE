package com.microide.feature.sync.update

import com.microide.core.common.network.createMicroIdeHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable

/** Server-declared mobile version policy returned by `GET /api/v1/system/info`. */
@Serializable
data class AppUpdatePolicy(
    val minAndroidVersionCode: Int = 1,
    val latestAndroidVersionCode: Int = 1,
    val playStoreUrl: String = DEFAULT_PLAY_STORE_URL,
    val minIosVersion: String = "1.0.0",
) {
    companion object {
        const val DEFAULT_PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=uz.mosin.microide"
    }
}

sealed interface UpdateRequirement {
    data object UpToDate : UpdateRequirement
    data class OptionalUpdate(val latestVersionCode: Int, val playStoreUrl: String) : UpdateRequirement
    data class ForceUpdateRequired(
        val minVersionCode: Int,
        val currentVersionCode: Int,
        val playStoreUrl: String,
    ) : UpdateRequirement
}

fun interface AppUpdateChecker {
    suspend fun check(currentAndroidVersionCode: Int): UpdateRequirement
}

fun evaluateUpdateRequirement(currentVersionCode: Int, policy: AppUpdatePolicy): UpdateRequirement = when {
    currentVersionCode < policy.minAndroidVersionCode ->
        UpdateRequirement.ForceUpdateRequired(
            minVersionCode = policy.minAndroidVersionCode,
            currentVersionCode = currentVersionCode,
            playStoreUrl = policy.playStoreUrl.ifBlank { AppUpdatePolicy.DEFAULT_PLAY_STORE_URL },
        )
    currentVersionCode < policy.latestAndroidVersionCode ->
        UpdateRequirement.OptionalUpdate(
            latestVersionCode = policy.latestAndroidVersionCode,
            playStoreUrl = policy.playStoreUrl.ifBlank { AppUpdatePolicy.DEFAULT_PLAY_STORE_URL },
        )
    else -> UpdateRequirement.UpToDate
}

/**
 * Fetches `/api/v1/system/info` to check whether a mandatory or optional Android update is required.
 * Fails open (`UpToDate`) when offline so local editing and USB OTG serial monitoring remain usable offline.
 */
class KtorAppUpdateChecker(
    private val client: HttpClient,
    private val baseUrl: String,
) : AppUpdateChecker {

    override suspend fun check(currentAndroidVersionCode: Int): UpdateRequirement =
        runCatching {
            val policy = client.get("${baseUrl.trimEnd('/')}/system/info").body<AppUpdatePolicy>()
            evaluateUpdateRequirement(currentAndroidVersionCode, policy)
        }.getOrElse {
            UpdateRequirement.UpToDate
        }

    companion object {
        fun create(baseUrl: String): KtorAppUpdateChecker =
            KtorAppUpdateChecker(
                client = createMicroIdeHttpClient(requestTimeoutMs = 6_000L, socketTimeoutMs = 6_000L),
                baseUrl = baseUrl,
            )
    }
}
