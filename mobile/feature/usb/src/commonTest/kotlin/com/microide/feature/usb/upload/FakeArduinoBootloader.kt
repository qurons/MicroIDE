package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Test double for the ATmega16U2 Arduino bootloader (MI-125). Parses each STK500 v1 command, validates the
 * page CRC the uploader computed, and replies with the expected `STK_INSYNC` + status bytes so the full
 * page-flashing sequence runs without hardware. `failSync` / `failPageStatus` exercise the error paths.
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
    var loadAddressCount = 0
        private set
    var pageLoadCount = 0
        private set
    var pageEraseCount = 0
        private set
    var pageWriteCount = 0
        private set
    var leaveBootCount = 0
        private set
    var totalPageBytes = 0
        private set
    var lastCrcValid = true
        private set

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        if (bytes.isEmpty()) return AppResult.success(Unit)
        when (bytes[0].toInt() and 0xFF) {
            CM_GET_SYNC -> {
                syncCount++
                if (!failSync) reply(STK_OK)
            }
            CM_LOAD_ADDRESS -> {
                loadAddressCount++
                reply(STK_OK)
            }
            CM_LOAD_PAGE -> {
                pageLoadCount++
                val size = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
                val data = bytes.copyOfRange(3, 3 + size)
                val crc = ((bytes[3 + size].toInt() and 0xFF) shl 8) or (bytes[4 + size].toInt() and 0xFF)
                totalPageBytes += size
                lastCrcValid = crc == crc16(data)
                reply(if (failPageStatus != 0) failPageStatus else STK_OK)
            }
            CM_PAGE_ERASE -> {
                pageEraseCount++
                reply(STK_OK)
            }
            CM_PAGE_WRITE -> {
                pageWriteCount++
                reply(STK_OK)
            }
            CM_LEAVE_BOOT -> {
                leaveBootCount++
                reply(STK_OK)
            }
        }
        return AppResult.success(Unit)
    }

    private fun reply(status: Int) {
        _incoming.tryEmit(byteArrayOf(STK_INSYNC.toByte(), status.toByte()))
    }

    private companion object {
        const val CM_GET_SYNC = 0x30
        const val CM_LOAD_ADDRESS = 0x46
        const val CM_PAGE_ERASE = 0x47
        const val CM_PAGE_WRITE = 0x48
        const val CM_LOAD_PAGE = 0x64
        const val CM_LEAVE_BOOT = 0x55
        const val STK_INSYNC = 0x14
        const val STK_OK = 0x10
    }
}
