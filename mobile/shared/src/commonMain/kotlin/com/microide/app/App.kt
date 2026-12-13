package com.microide.app

import androidx.compose.runtime.Composable
import com.microide.app.designsystem.MicroIdeTheme
import com.microide.app.home.HomeScreen

/** Root composable shared by Android and iOS. Navigation/DI are introduced in MI-012. */
@Composable
fun App() {
    MicroIdeTheme {
        HomeScreen()
    }
}
