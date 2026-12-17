package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Test double for Optiboot (STK500 v1, avrdude `arduino` protocol). Parses every `<cmd …> 0x20` packet,
 * keeps an emulated flash so the test can compare what was programmed, answers READ_PAGE for verify and
 * replies `INSYNC OK`. `failSync` / `failPageStatus` exercise the error paths.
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

    val flash = ByteArray(32 * 1024) { 0xFF.toByte() }
    var syncCount = 0
        private set
    var loadAddressCount = 0
        private set
    var pageWriteCount = 0
        private set
    var pageReadCount = 0
        private set
    var leaveCount = 0
        private set
    var totalPageBytes = 0
        private set

    private var wordAddress = 0

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        if (bytes.isEmpty() || bytes.last() != Stk500Uploader.CRC_EOP) return AppResult.success(Unit)
        when (bytes[0]) {
            Stk500Uploader.STK_GET_SYNC -> {
                syncCount++
                if (!failSync) ok()
            }
            Stk500Uploader.STK_ENTER_PROGMODE -> ok()
            Stk500Uploader.STK_LOAD_ADDRESS -> {
                loadAddressCount++
                wordAddress = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
                ok()
            }
            Stk500Uploader.STK_PROG_PAGE -> {
                val size = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
                bytes.copyInto(flash, wordAddress * 2, 4, 4 + size)
                pageWriteCount++
                totalPageBytes += size
                if (failPageStatus != 0) {
                    _incoming.tryEmit(byteArrayOf(0x14, failPageStatus.toByte()))
                } else {
                    ok()
                }
            }
            Stk500Uploader.STK_READ_PAGE -> {
                val size = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
                pageReadCount++
                val start = wordAddress * 2
                _incoming.tryEmit(byteArrayOf(0x14) + flash.copyOfRange(start, start + size) + byteArrayOf(0x10))
            }
            Stk500Uploader.STK_LEAVE_PROGMODE -> {
                leaveCount++
                ok()
            }
        }
        return AppResult.success(Unit)
    }

    private fun ok() {
        _incoming.tryEmit(byteArrayOf(0x14, 0x10))
    }
}
