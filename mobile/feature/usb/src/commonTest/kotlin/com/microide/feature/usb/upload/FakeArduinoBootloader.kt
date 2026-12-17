package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Byte-exact STK500v1 / Optiboot test double (MI-125 / P0-04). Validates `CRC_EOP (0x20)` framing,
 * 16-bit LE word addressing (`0x55`), and flash page writes (`0x64 lenHi lenLo 'F' <data> 0x20`),
 * capturing the programmed flash bytes so tests can assert exact binary content after Intel HEX decoding.
 */
class FakeArduinoBootloader(
    private val failSync: Boolean = false,
    private val failPageStatus: Int = 0,
) : SerialTransport {

    override val isOpen: Boolean = true

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 512)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()

    override suspend fun open(settings: SerialSettings): AppResult<Unit> = AppResult.success(Unit)
    override suspend fun close() = Unit

    var syncCount = 0
        private set
    var enterProgModeCount = 0
        private set
    var loadAddressCount = 0
        private set
    var pageProgCount = 0
        private set
    var leaveProgModeCount = 0
        private set
    var totalPageBytes = 0
        private set
    val programmedAddresses = mutableListOf<Int>()
    val programmedBytes = mutableListOf<Byte>()

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        if (bytes.isEmpty()) return AppResult.success(Unit)
        val op = bytes[0].toInt() and 0xFF
        val eop = bytes.last().toInt() and 0xFF
        if (eop != CRC_EOP) {
            reply(STK_NOSYNC)
            return AppResult.success(Unit)
        }
        when (op) {
            STK_GET_SYNC -> {
                syncCount++
                if (!failSync) reply(STK_OK)
            }
            STK_ENTER_PROGMODE -> {
                enterProgModeCount++
                reply(STK_OK)
            }
            STK_LOAD_ADDRESS -> {
                require(bytes.size == 4) { "STK_LOAD_ADDRESS expects 4 bytes" }
                val wordAddr = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
                programmedAddresses += wordAddr
                loadAddressCount++
                reply(STK_OK)
            }
            STK_PROG_PAGE -> {
                pageProgCount++
                val size = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
                val memType = bytes[3].toInt() and 0xFF
                require(memType == MEMTYPE_FLASH) { "Expected flash memtype 'F' (0x46), got 0x${memType.toString(16)}" }
                require(bytes.size == 4 + size + 1) { "STK_PROG_PAGE frame size mismatch" }
                val data = bytes.copyOfRange(4, 4 + size)
                totalPageBytes += size
                data.forEach { programmedBytes += it }
                reply(if (failPageStatus != 0) failPageStatus else STK_OK)
            }
            STK_LEAVE_PROGMODE -> {
                leaveProgModeCount++
                reply(STK_OK)
            }
        }
        return AppResult.success(Unit)
    }

    private fun reply(status: Int) {
        _incoming.tryEmit(byteArrayOf(STK_INSYNC.toByte(), status.toByte()))
    }

    private companion object {
        const val STK_OK = 0x10
        const val STK_INSYNC = 0x14
        const val STK_NOSYNC = 0x15
        const val CRC_EOP = 0x20
        const val STK_GET_SYNC = 0x30
        const val STK_ENTER_PROGMODE = 0x50
        const val STK_LEAVE_PROGMODE = 0x51
        const val STK_LOAD_ADDRESS = 0x55
        const val STK_PROG_PAGE = 0x64
        const val MEMTYPE_FLASH = 0x46
    }
}
