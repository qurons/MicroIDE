package com.microide.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.microide.android.security.AndroidKeystoreTokenStore
import com.microide.app.App
import com.microide.app.di.AppGraph
import com.microide.core.db.AndroidPreferences
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase
import com.microide.feature.files.AtomicDiskProjectFileStore
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.usb.serial.CdcAcmSerialTransport
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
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
        val graph = AppGraph(
            logger = (application as MicroIdeApplication).logger,
            database = newDatabase(DriverFactory(applicationContext)),
            boardApiBaseUrl = BuildConfig.BACKEND_BASE_URL,
            tokenStore = AndroidKeystoreTokenStore(applicationContext),
            fileStoreOverride = diskStore,
            preferences = AndroidPreferences(applicationContext),
            serialTransportFactory = { deviceName -> CdcAcmSerialTransport(applicationContext, deviceName) },
        ).also {
            it.seedOfflineCatalogIfEmpty()
            it.seedDefaultProjectIfEmpty()
        }
        setContent {
            App(
                graph = graph,
                onDarkThemeChanged = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                    )
                },
            )
        }
    }
}
