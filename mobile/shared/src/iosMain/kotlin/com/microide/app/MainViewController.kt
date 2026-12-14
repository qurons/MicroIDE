package com.microide.app

import androidx.compose.ui.window.ComposeUIViewController
import com.microide.app.di.AppGraph
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase
import platform.UIKit.UIViewController

@Suppress("FunctionName", "unused") // Called from Swift.
fun MainViewController(): UIViewController {
    // MI-042f: inject the platform SQLDelight driver (native) so the board cache persists across restarts.
    val graph = AppGraph(database = newDatabase(DriverFactory()))
    return ComposeUIViewController { App(graph) }
}
