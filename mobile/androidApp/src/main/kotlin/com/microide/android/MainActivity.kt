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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // MI-042f/fw: inject the platform SQLDelight driver (cache persists) and the live backend base URL
        // so the board browser uses KtorBoardApi against /api/v1/boards (falls back to cache offline).
        val graph = AppGraph(
            logger = (application as MicroIdeApplication).logger,
            database = newDatabase(DriverFactory(applicationContext)),
            boardApiBaseUrl = BuildConfig.BACKEND_BASE_URL,
            tokenStore = AndroidKeystoreTokenStore(applicationContext),
        )
        setContent { App(graph) }
    }
}
