package com.microide.feature.usb

import androidx.compose.runtime.Composable

/**
 * iOS has no USB Host enumeration for external boards (ADR-0001, Android-first; MI-162 will revisit).
 * The screen renders the [UsbDiscoveryState.Unsupported] branch.
 */
@Composable
actual fun rememberUsbDeviceSource(): UsbDeviceSource = UnsupportedUsbDeviceSource()
