package com.microide.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.microide.android.security.AndroidKeystoreTokenStore
import com.microide.app.App
import com.microide.app.di.AppGraph
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase
import com.microide.feature.files.AtomicDiskProjectFileStore
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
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
                    "void setup() {\n  Serial.begin(115200);\n  pinMode(LED_BUILTIN, OUTPUT);\n}\n\nvoid loop() {\n  digitalWrite(LED_BUILTIN, HIGH);\n  delay(500);\n  digitalWrite(LED_BUILTIN, LOW);\n  delay(500);\n}\n",
                )
            }
        }
        val graph = AppGraph(
            logger = (application as MicroIdeApplication).logger,
            database = newDatabase(DriverFactory(applicationContext)),
            boardApiBaseUrl = BuildConfig.BACKEND_BASE_URL,
            tokenStore = AndroidKeystoreTokenStore(applicationContext),
            fileStoreOverride = diskStore,
        )
        setContent { App(graph) }
    }
}
