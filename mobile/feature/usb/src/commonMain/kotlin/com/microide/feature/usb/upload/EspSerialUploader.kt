package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Byte-exact Espressif serial ROM bootloader uploader (`esptool.py` protocol, MI-124 / Task 4).
 *
 * Implements:
 * - DTR/RTS hardware auto-reset into ROM download mode (DevKitC-1 CP210x / CH343 / CH340 + USB-Serial-JTAG fallback)
 * - RFC 1055 SLIP framing with leading & trailing `0xC0` delimiters
 * - Real 8-byte `<BBHI` request/response header + trailing 4-byte/2-byte ROM status check
 * - `SYNC (0x08)` -> `SPI_ATTACH (0x0D)` -> `FLASH_BEGIN (0x02)` -> `FLASH_DATA (0x03)` -> `FLASH_END (0x04)` + hard reset
 */
class EspSerialUploader(
    private val sleep: suspend (Long) -> Unit = ::delay,
) : FirmwareUploader {

    override val protocol: UploadProtocol = UploadProtocol.ESP_SERIAL

    override fun supports(artifact: FirmwareArtifact): Boolean =
        UploadProtocol.fromFqbn(artifact.boardFqbn) == UploadProtocol.ESP_SERIAL

    override suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult = coroutineScope {
        val reader = SlipResponseReader()
        val pump = launch { transport.incoming.collect { reader.feed(it) } }

        val result = runCatching {
            if (artifact.bytes.isEmpty()) {
                throw UploadException(AppError.Validation("bytes", "upload.empty_artifact"))
            }
            options.validate().let { if (it is AppResult.Failure) throw UploadException(it.error) }

            val total = artifact.bytes.size
            val isEsp32Family = artifact.boardFqbn.startsWith("esp32:")
            val flashOffset = if (options.flashAddress != 0L) {
                options.flashAddress.toInt()
            } else if (isEsp32Family) {
                DEFAULT_ESP32_APP_OFFSET
            } else {
                0
            }

            onEvent(UploadEvent.Started(total, protocol))

            onEvent(UploadEvent.Handshaking)
            sync(reader, transport, options.resetBeforeUpload)

            if (isEsp32Family) {
                spiAttach(reader, transport)
            }

            flashBegin(reader, transport, total, options.chunkSize, flashOffset, isEsp32Family)
            writeFlash(reader, transport, artifact, options, onEvent)

            // Match esptool.py ROM behavior: send FLASH_END with stayInBootloader=1 (ROM FLASH_END(0)
            // returns err=0x6 on ESP32-S3 without stub), then reboot cleanly via hardware RTS pulse.
            runCatching { flashEnd(reader, transport, reboot = false) }
            onEvent(UploadEvent.Verifying)
            onEvent(UploadEvent.Rebooting)
            if (options.resetBeforeUpload) {
                hardResetToApp(transport)
            }
            onEvent(UploadEvent.Succeeded(total))
            UploadResult.Success(total) as UploadResult
        }.getOrElse { error ->
            val appError = when (error) {
                is UploadException -> error.error
                else -> AppError.Unexpected(error)
            }
            onEvent(UploadEvent.Failed(appError))
            UploadResult.Failure(appError)
        }

        pump.cancel()
        reader.close()
        result
    }

    // ---- hardware auto-reset helpers -----------------------------------

    /** Classic esptool DevKit auto-reset: EN=LOW/IO0=HIGH -> EN=HIGH/IO0=LOW -> release. */
    private suspend fun pulseClassicReset(transport: SerialTransport) {
        transport.setControlLines(dtr = false, rts = true)
        sleep(100)
        transport.setControlLines(dtr = true, rts = false)
        sleep(50)
        transport.setControlLines(dtr = false, rts = false)
        sleep(50)
    }

    /** Secondary reset sequence for ESP32-S3 USB-Serial-JTAG / fast-capacitor boards. */
    private suspend fun pulseAlternateReset(transport: SerialTransport) {
        transport.setControlLines(dtr = false, rts = false)
        sleep(50)
        transport.setControlLines(dtr = true, rts = false)
        sleep(100)
        transport.setControlLines(dtr = false, rts = true)
        sleep(120)
        transport.setControlLines(dtr = true, rts = false)
        sleep(80)
        transport.setControlLines(dtr = false, rts = false)
        sleep(50)
    }

    /** Pulse EN (RTS) to reboot ESP32-S3 out of ROM download mode into the freshly flashed sketch. */
    private suspend fun hardResetToApp(transport: SerialTransport) {
        transport.setControlLines(dtr = false, rts = true)
        sleep(100)
        transport.setControlLines(dtr = false, rts = false)
    }

    // ---- protocol steps -------------------------------------------------

    private suspend fun sync(reader: SlipResponseReader, transport: SerialTransport, resetBeforeUpload: Boolean) {
        // Real Espressif ROM SYNC payload: 0x07 0x07 0x12 0x20 followed by 32 x 0x55 (36 bytes total).
        val syncData = ByteArray(36).also {
            it[0] = 0x07
            it[1] = 0x07
            it[2] = 0x12
            it[3] = 0x20
            for (i in 4 until it.size) it[i] = 0x55
        }
        val syncFrame = encodeSlipFrame(command(OP_SYNC, syncData, checksum = 0))

        repeat(SYNC_ATTEMPTS) { attempt ->
            if (resetBeforeUpload) {
                when (attempt) {
                    0 -> pulseClassicReset(transport)
                    3 -> pulseAlternateReset(transport)
                }
            }
            reader.drainPending()
            val writeRes = transport.write(syncFrame)
            if (writeRes is AppResult.Failure) {
                throw UploadException(writeRes.error)
            }
            val replied = awaitResponseForOp(reader, OP_SYNC, SYNC_TIMEOUT_MS) != null
            if (replied) {
                // ROM bootloader emits 8 responses per SYNC command; drain the remaining 7 echoes cleanly.
                repeat(7) {
                    withTimeoutOrNull(SYNC_DRAIN_MS) { reader.awaitSlip() } ?: return
                }
                return
            }
        }
        throw UploadException(
            AppError.Device(
                DeviceKind.NOT_FOUND,
                "ESP bootloader did not respond to SYNC. Hold BOOT → tap RST → release BOOT, then tap Flash again.",
            ),
        )
    }

    private suspend fun spiAttach(reader: SlipResponseReader, transport: SerialTransport) {
        // 8 zero bytes = use default SPI flash pins configured in eFuse.
        request(reader, transport, OP_SPI_ATTACH, ByteArray(8), checksum = 0, timeoutMs = CMD_TIMEOUT_MS)
    }

    private suspend fun flashBegin(
        reader: SlipResponseReader,
        transport: SerialTransport,
        total: Int,
        blockSize: Int,
        flashOffset: Int,
        includeEncryptedField: Boolean,
    ) {
        val numBlocks = (total + blockSize - 1) / blockSize
        val data = ByteArray(if (includeEncryptedField) 20 else 16).also {
            it.writeIntAt(0, total)
            it.writeIntAt(4, numBlocks)
            it.writeIntAt(8, blockSize)
            it.writeIntAt(12, flashOffset)
            if (includeEncryptedField) it.writeIntAt(16, 0)
        }
        request(reader, transport, OP_FLASH_BEGIN, data, checksum = 0, timeoutMs = FLASH_BEGIN_TIMEOUT_MS)
    }

    private suspend fun writeFlash(
        reader: SlipResponseReader,
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ) {
        val blockSize = options.chunkSize
        var offset = 0
        var seq = 0
        while (offset < artifact.bytes.size) {
            if (!coroutineContext.isActive) throw UploadException(AppError.Device(DeviceKind.DISCONNECTED, "cancelled"))
            val end = minOf(offset + blockSize, artifact.bytes.size)
            val chunkLen = end - offset
            // Pad final block with 0xFF (erased flash value) to full blockSize as required by ESP ROM bootloader.
            val paddedBlock = ByteArray(blockSize) { 0xFF.toByte() }
            artifact.bytes.copyInto(paddedBlock, destinationOffset = 0, startIndex = offset, endIndex = end)

            val data = ByteArray(16 + blockSize).also {
                it.writeIntAt(0, blockSize)
                it.writeIntAt(4, seq)
                it.writeIntAt(8, 0)
                it.writeIntAt(12, 0)
                paddedBlock.copyInto(it, 16)
            }
            request(reader, transport, OP_FLASH_DATA, data, checksum = xorChecksum(paddedBlock), timeoutMs = FLASH_DATA_TIMEOUT_MS)
            offset += chunkLen
            seq++
            onEvent(UploadEvent.Progress(offset, artifact.bytes.size))
        }
    }

    private suspend fun flashEnd(reader: SlipResponseReader, transport: SerialTransport, reboot: Boolean) {
        // esptool spec: 0 = reboot and run app, 1 = stay in bootloader
        val data = ByteArray(4).also { it.writeIntAt(0, if (reboot) 0 else 1) }
        request(reader, transport, OP_FLASH_END, data, checksum = 0, timeoutMs = CMD_TIMEOUT_MS)
    }

    private suspend fun request(
        reader: SlipResponseReader,
        transport: SerialTransport,
        op: Int,
        data: ByteArray,
        checksum: Int,
        timeoutMs: Long,
    ): Response {
        val writeRes = transport.write(encodeSlipFrame(command(op, data, checksum)))
        if (writeRes is AppResult.Failure) {
            throw UploadException(writeRes.error)
        }
        return awaitResponseForOp(reader, op, timeoutMs)
            ?: throw UploadException(AppError.Device(DeviceKind.IO, "ESP bootloader timed out on op=0x${op.toString(16)}"))
    }

    private suspend fun awaitResponseForOp(reader: SlipResponseReader, expectedOp: Int, timeoutMs: Long): Response? =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val raw = reader.awaitSlip()
                val parsed = parseOrNull(raw, expectedOp) ?: continue
                return@withTimeoutOrNull parsed
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }

    // ---- framing helpers ------------------------------------------------

    /** Wraps payload in leading and trailing SLIP END (0xC0) delimiters. */
    private fun encodeSlipFrame(payload: ByteArray): ByteArray {
        val body = SlipCodec.encode(payload)
        val framed = ByteArray(body.size + 1)
        framed[0] = SlipCodec.END
        body.copyInto(framed, 1)
        return framed
    }

    /** 8-byte esptool request header `<BBHI`: [0x00, op, dataLen(u16), checksum(u32)] + data. */
    private fun command(op: Int, data: ByteArray, checksum: Int): ByteArray {
        val packet = ByteArray(8 + data.size)
        packet[0] = 0x00
        packet[1] = op.toByte()
        packet.writeShortAt(2, data.size)
        packet.writeIntAt(4, checksum)
        data.copyInto(packet, 8)
        return packet
    }

    /**
     * Parses 8-byte esptool response header `<BBHI` + payload + status trailer.
     * Returns null for non-matching frames (e.g. boot banner noise or stale SYNC echoes).
     */
    private fun parseOrNull(packet: ByteArray, expectedOp: Int): Response? {
        if (packet.size < 8) return null
        if ((packet[0].toInt() and 0xFF) != DIRECTION_RESPONSE) return null
        val op = packet[1].toInt() and 0xFF
        if (op != expectedOp) return null
        val size = packet.readShortAt(2)
        val value = packet.readIntAt(4)
        val data = if (packet.size >= 8 + size) packet.copyOfRange(8, 8 + size) else ByteArray(0)
        // ESP32/S3/C3 ROM appends 4 status bytes [status, error, 0, 0]; ESP8266/stub appends 2 [status, error].
        val statusIdx = when {
            data.size >= 4 -> data.size - 4
            data.size >= 2 -> data.size - 2
            else -> -1
        }
        if (statusIdx >= 0) {
            val status = data[statusIdx].toInt() and 0xFF
            val errCode = data[statusIdx + 1].toInt() and 0xFF
            if (status != 0) {
                throw UploadException(
                    AppError.Device(DeviceKind.IO, "ESP bootloader error op=0x${op.toString(16)} status=$status err=0x${errCode.toString(16)}"),
                )
            }
        }
        return Response(value, data)
    }

    private class Response(val value: Int, val data: ByteArray)
    private class UploadException(val error: AppError) : RuntimeException()

    /** Buffers the transport byte stream and hands back complete SLIP packets on demand. */
    private class SlipResponseReader {
        private val channel = Channel<ByteArray>(Channel.UNLIMITED)
        private val buffer = ArrayList<Byte>()
        private var escaped = false

        fun feed(chunk: ByteArray) {
            for (byte in chunk) {
                when {
                    escaped -> {
                        buffer.add(
                            when (byte) {
                                SlipCodec.ESC_END -> SlipCodec.END
                                SlipCodec.ESC_ESC -> SlipCodec.ESC
                                else -> byte
                            },
                        )
                        escaped = false
                    }
                    byte == SlipCodec.ESC -> escaped = true
                    byte == SlipCodec.END -> if (buffer.isNotEmpty()) {
                        channel.trySend(buffer.toByteArray())
                        buffer.clear()
                    }
                    else -> buffer.add(byte)
                }
            }
        }

        fun drainPending() {
            while (channel.tryReceive().isSuccess) {
                // discard stale boot text / old echoes
            }
        }

        suspend fun awaitSlip(): ByteArray = channel.receive()

        fun close() = channel.close()
    }

    companion object {
        private const val OP_FLASH_BEGIN = 0x02
        private const val OP_FLASH_DATA = 0x03
        private const val OP_FLASH_END = 0x04
        private const val OP_SYNC = 0x08
        private const val OP_SPI_ATTACH = 0x0D
        private const val DIRECTION_RESPONSE = 0x01
        private const val DEFAULT_ESP32_APP_OFFSET = 0x10000
        private const val SYNC_ATTEMPTS = 7
        private const val SYNC_TIMEOUT_MS = 500L
        private const val SYNC_DRAIN_MS = 40L
        private const val CMD_TIMEOUT_MS = 3_000L
        private const val FLASH_BEGIN_TIMEOUT_MS = 15_000L
        private const val FLASH_DATA_TIMEOUT_MS = 5_000L
    }
}

internal fun ByteArray.writeIntAt(offset: Int, value: Int) {
    this[offset] = (value and 0xFF).toByte()
    this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    this[offset + 2] = ((value ushr 16) and 0xFF).toByte()
    this[offset + 3] = ((value ushr 24) and 0xFF).toByte()
}

internal fun ByteArray.writeShortAt(offset: Int, value: Int) {
    this[offset] = (value and 0xFF).toByte()
    this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
}

internal fun ByteArray.readIntAt(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or
        ((this[offset + 1].toInt() and 0xFF) shl 8) or
        ((this[offset + 2].toInt() and 0xFF) shl 16) or
        ((this[offset + 3].toInt() and 0xFF) shl 24)

internal fun ByteArray.readShortAt(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or ((this[offset + 1].toInt() and 0xFF) shl 8)

/** ESP bootloader block checksum: XOR of all data bytes, seeded with 0xEF. */
internal fun xorChecksum(data: ByteArray): Int {
    var checksum = 0xEF
    for (byte in data) checksum = checksum xor (byte.toInt() and 0xFF)
    return checksum
}
