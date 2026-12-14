package com.microide.feature.usb

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Android: back the source with the application context and tie broadcast-receiver registration to the
 * composition lifetime, so leaving the screen releases the receivers.
 */
@Composable
actual fun rememberUsbDeviceSource(): UsbDeviceSource {
    val appContext = LocalContext.current.applicationContext
    val source = remember(appContext) { AndroidUsbDeviceSource(appContext) }
    DisposableEffect(source) {
        source.start()
        onDispose { source.stop() }
    }
    return source
}
