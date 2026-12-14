package com.microide.app

import androidx.compose.ui.window.ComposeUIViewController
import com.microide.app.di.AppGraph
import com.microide.app.security.IosKeychainTokenStore
import com.microide.core.db.DriverFactory
import com.microide.core.db.newDatabase
import platform.UIKit.UIViewController

@Suppress("FunctionName", "unused") // Called from Swift.
fun MainViewController(): UIViewController {
    // MI-042f/fw + MI-162: inject the native SQLDelight driver, Keychain token store, and local backend URL.
    val graph = AppGraph(
        database = newDatabase(DriverFactory()),
        boardApiBaseUrl = "http://localhost:8080/api/v1",
        tokenStore = IosKeychainTokenStore(),
    )
    return ComposeUIViewController { App(graph) }
}
