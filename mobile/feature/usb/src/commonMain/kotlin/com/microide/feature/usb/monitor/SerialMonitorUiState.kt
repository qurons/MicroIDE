package com.microide.feature.usb.monitor

import com.microide.core.common.result.AppError
import com.microide.feature.usb.serial.SerialSettings

/** Connection lifecycle shown to the user (MI-122). */
enum class MonitorStatus { IDLE, CONNECTED, DISCONNECTED, ERROR }

enum class DisplayMode { ASCII, HEX }

enum class TxMode { TEXT, HEX }

/** Immutable snapshot the Serial Monitor screen renders. */
data class SerialMonitorUiState(
    val status: MonitorStatus = MonitorStatus.IDLE,
    val settings: SerialSettings = SerialSettings.DEFAULT,
    val entries: List<SerialLogEntry> = emptyList(),
    val paused: Boolean = false,
    val dropped: Int = 0,
    val pausedDroppedBytes: Int = 0,
    val displayMode: DisplayMode = DisplayMode.ASCII,
    val error: AppError? = null,
) {
    val isConnected: Boolean get() = status == MonitorStatus.CONNECTED
}
