package com.microide.feature.usb.monitor

import com.microide.feature.usb.serial.LineEnding
import com.microide.feature.usb.serial.SerialSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SerialSessionSnapshot(
    val settings: SerialSettings = SerialSettings.DEFAULT,
    val txText: String = "",
    val txMode: TxMode = TxMode.TEXT,
    val lineEnding: LineEnding = LineEnding.LF,
)

/**
 * Workspace-scoped Serial Monitor preferences & draft TX input that persist across bottom-bar tab switches.
 */
class SerialSessionState {
    private val _state = MutableStateFlow(SerialSessionSnapshot())
    val state: StateFlow<SerialSessionSnapshot> = _state.asStateFlow()

    fun updateSettings(settings: SerialSettings) {
        _state.update { it.copy(settings = settings) }
    }

    fun updateTxText(text: String) {
        _state.update { it.copy(txText = text) }
    }

    fun updateTxMode(mode: TxMode) {
        _state.update { it.copy(txMode = mode) }
    }

    fun updateLineEnding(ending: LineEnding) {
        _state.update { it.copy(lineEnding = ending) }
    }
}
