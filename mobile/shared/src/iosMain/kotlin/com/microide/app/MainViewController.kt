package com.microide.app

import androidx.compose.ui.window.ComposeUIViewController
import com.microide.app.di.AppGraph
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase
import platform.UIKit.UIViewController

@Suppress("FunctionName", "unused") // Called from Swift.
fun MainViewController(): UIViewController {
    // MI-042f/fw: inject the native SQLDelight driver (cache persists) + the live backend base URL so the
    // board browser uses KtorBoardApi against /api/v1/boards (iOS simulator reaches the Mac host on localhost).
    val graph = AppGraph(
        database = newDatabase(DriverFactory()),
        boardApiBaseUrl = "http://localhost:8080/api/v1",
    )
    return ComposeUIViewController { App(graph) }
}
