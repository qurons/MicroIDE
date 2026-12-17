package com.microide.android

import android.app.Application
import android.content.pm.ApplicationInfo
import com.microide.android.security.AndroidKeystoreTokenStore
import com.microide.app.di.AppGraph
import com.microide.core.common.logging.LogLevel
import com.microide.core.common.logging.Logger
import com.microide.core.common.logging.StructuredLogger
import com.microide.core.common.logging.platformLogSink
import com.microide.core.db.AndroidPreferences
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase
import com.microide.feature.build.offline.AndroidToolchainRunner
import com.microide.feature.files.AtomicDiskProjectFileStore
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.usb.AndroidUsbDeviceSource
import com.microide.feature.usb.serial.CdcAcmSerialTransport
import java.io.File

class MicroIdeApplication : Application() {

    lateinit var logger: Logger
        private set

    /**
     * Application-scoped dependency graph so screen rotations, theme switches, and multi-window resizes
     * preserve navigation state, editor buffers, build workflows, and serial monitor sessions.
     */
    val appGraph: AppGraph by lazy {
        val diskStore = AtomicDiskProjectFileStore(File(applicationContext.filesDir, "workspace")).also { store ->
            val existing = (store.tree() as? FileResult.Ok)?.value.orEmpty()
            if (existing.isEmpty()) {
                store.createFile(
                    FilePath.of("src/main.ino"),
                    "#include <Arduino.h>\n#include \"pins.h\"\n\n// ESP32-S3 Telemetry Loop\nconstexpr int BAUD = 115200;\n\nvoid setup() {\n  Serial.begin(BAUD);\n  pinMode(LED_PIN, OUTPUT);\n}\n\nvoid loop() {\n  Serial.println(\"T=24.6C H=51% OK\");\n  digitalWrite(LED_PIN, HIGH);\n  delay(500);\n  digitalWrite(LED_PIN, LOW);\n  delay(500);\n}\n",
                )
                store.createFile(
                    FilePath.of("src/pins.h"),
                    "#pragma once\n\nconstexpr int LED_PIN = 2;\nconstexpr int SENSOR_PIN = 4;\n",
                )
                store.createFile(
                    FilePath.of("microide.json"),
                    "{\n  \"schemaVersion\": 1,\n  \"name\": \"SmartGreenhouse_S3\",\n  \"boardFqbn\": \"esp32:esp32:esp32s3\"\n}\n",
                )
            }
        }
        val usbSource = AndroidUsbDeviceSource(applicationContext).also { it.start() }
        AppGraph(
            logger = logger,
            database = newDatabase(DriverFactory(applicationContext)),
            boardApiBaseUrl = BuildConfig.BACKEND_BASE_URL,
            tokenStore = AndroidKeystoreTokenStore(applicationContext),
            fileStoreOverride = diskStore,
            preferences = AndroidPreferences(applicationContext),
            serialTransportFactory = { deviceName -> CdcAcmSerialTransport(applicationContext, deviceName) },
            usbDeviceSource = usbSource,
            toolchainRunner = AndroidToolchainRunner(applicationContext),
            appVersionCode = BuildConfig.VERSION_CODE,
        ).also {
            it.seedOfflineCatalogIfEmpty()
            it.seedDefaultProjectIfEmpty()
        }
    }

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
