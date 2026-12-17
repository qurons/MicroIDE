package com.microide.android

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Google Play In-App Updates helper (100% Play Policy compliant — never sideloads external APKs).
 *
 * - On launch & resume: checks Google Play for an available update and starts the native `IMMEDIATE`
 *   in-app update flow when allowed (or resumes an in-progress immediate update).
 * - When triggered from the backend-driven Force Update overlay: attempts native `IMMEDIATE` update first
 *   and falls back cleanly to opening the official Google Play listing (`uz.mosin.microide`).
 */
class PlayInAppUpdateHelper(activity: ComponentActivity) {

    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(activity)

    fun checkAndStartImmediateUpdate(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        onNotAvailable: (() -> Unit)? = null,
    ) {
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                val needsImmediate =
                    (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) ||
                        info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                if (needsImmediate) {
                    runCatching {
                        appUpdateManager.startUpdateFlowForResult(
                            info,
                            launcher,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                        )
                    }.onFailure {
                        onNotAvailable?.invoke()
                    }
                } else {
                    onNotAvailable?.invoke()
                }
            }
            .addOnFailureListener {
                onNotAvailable?.invoke()
            }
    }

    fun triggerUpdateOrOpenStore(
        activity: ComponentActivity,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        playStoreUrl: String,
    ) {
        checkAndStartImmediateUpdate(launcher) {
            openPlayStore(activity, playStoreUrl)
        }
    }

    companion object {
        fun openPlayStore(activity: ComponentActivity, playStoreUrl: String) {
            val pkg = activity.packageName.removeSuffix(".debug").removeSuffix(".benchmark")
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                activity.startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(playStoreUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { activity.startActivity(webIntent) }
            }
        }
    }
}
