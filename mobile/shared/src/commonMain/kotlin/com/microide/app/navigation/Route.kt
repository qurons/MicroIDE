package com.microide.app.navigation

import com.microide.feature.files.FilePath

/** Typed app routes (MI-012). Replaces the ad-hoc string ids + private enum used for state routing. */
sealed interface Route {
    data object Home : Route
    data object Projects : Route
    data object EditorLab : Route
    data class ProjectEditor(val path: FilePath) : Route
    data object UsbLab : Route
    data object SerialMonitor : Route
    data object Build : Route
    data object Files : Route
    data object Boards : Route
    data object Libraries : Route
    data object Account : Route
    data class Hub(val initialTab: Int = 0) : Route
}
