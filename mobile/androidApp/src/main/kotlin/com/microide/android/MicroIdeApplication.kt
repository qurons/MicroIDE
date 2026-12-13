package com.microide.android

import android.app.Application
import android.content.pm.ApplicationInfo
import com.microide.core.common.logging.LogLevel
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.StructuredLogger
import com.microide.core.common.logging.platformLogSink

class MicroIdeApplication : Application() {

    lateinit var logger: Logger
        private set

    override fun onCreate() {
        super.onCreate()
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        logger = StructuredLogger(
            tag = "app",
            sinks = listOf(platformLogSink()),
            minLevel = if (debuggable) LogLevel.DEBUG else LogLevel.WARN,
        )
        logger.info("Application started", mapOf("version" to packageVersion()))
    }

    private fun packageVersion(): String =
        runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "unknown"
}
