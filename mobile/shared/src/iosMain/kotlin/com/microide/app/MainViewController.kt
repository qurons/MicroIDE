package com.microide.app

import androidx.compose.ui.window.ComposeUIViewController
import com.microide.app.di.AppGraph
import com.microide.app.security.IosKeychainTokenStore
import com.microide.core.db.DriverFactory
import com.microide.core.db.IosPreferences
import com.microide.core.db.newDatabase
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.IosDiskProjectFileStore
import platform.Foundation.NSBundle
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIViewController

@Suppress("FunctionName", "unused") // Called from Swift.
fun MainViewController(onDarkThemeChanged: (Boolean) -> Unit = {}): UIViewController {
    val docsDir = (NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
        .firstOrNull() as? String) ?: "/tmp"
    val diskStore = IosDiskProjectFileStore("$docsDir/workspace").also { store ->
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
    val backendBaseUrl = (NSBundle.mainBundle.objectForInfoDictionaryKey("MicroIdeBackendBaseUrl") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "https://microide.mosin.uz/api/v1"

    val graph = AppGraph(
        database = newDatabase(DriverFactory()),
        boardApiBaseUrl = backendBaseUrl,
        tokenStore = IosKeychainTokenStore(),
        fileStoreOverride = diskStore,
        preferences = IosPreferences(),
    ).also {
        it.seedOfflineCatalogIfEmpty()
        it.seedDefaultProjectIfEmpty()
    }
    return ComposeUIViewController {
        App(
            graph = graph,
            onDarkThemeChanged = onDarkThemeChanged,
        )
    }
}
