package com.microide.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.home.HomeScreen
import com.microide.feature.editor.lab.EditorLabScreen
import com.microide.feature.usb.lab.UsbLabScreen
import com.microide.feature.usb.monitor.SerialMonitorScreen

/**
 * Root composable shared by Android and iOS. Minimal state-based routing until the navigation library
 * decision (MI-012).
 */
@Composable
fun App() {
    val dark = isSystemInDarkTheme()
    var route by rememberSaveable { mutableStateOf(Route.HOME) }
    MicroIdeTheme(darkTheme = dark) {
        when (route) {
            Route.HOME -> HomeScreen(
                onFeatureClick = { id ->
                    when (id) {
                        "editor" -> route = Route.EDITOR_LAB
                        "devices" -> route = Route.USB_LAB
                        "serial" -> route = Route.SERIAL_MONITOR
                    }
                },
            )
            Route.EDITOR_LAB -> EditorLabScreen(onBack = { route = Route.HOME }, darkTheme = dark)
            Route.USB_LAB -> UsbLabScreen(onBack = { route = Route.HOME })
            Route.SERIAL_MONITOR -> SerialMonitorScreen(onBack = { route = Route.HOME })
        }
    }
}

private enum class Route { HOME, EDITOR_LAB, USB_LAB, SERIAL_MONITOR }
