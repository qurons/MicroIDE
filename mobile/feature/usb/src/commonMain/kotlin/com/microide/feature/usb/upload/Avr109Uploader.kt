package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * AVR109 uploader for the Caterina bootloader on ATmega32U4 boards (Leonardo, Micro, Yún, Esplora).
 *
 * The caller must already have done the 1200 bps touch and reopened the *bootloader's* USB device (it
 * re-enumerates with a different PID); [transport] is that new port. Flow (avrdude `butterfly`):
 * `'S'` id → `'b'` block size → `'e'` chip erase → per block `'A' hi lo` + `'B' hi lo 'F' data` → `'L'`, `'E'`.
 */
class Avr109Uploader : FirmwareUploader {

    override val protocol: UploadProtocol = UploadProtocol.AVR_AVR109

    override fun supports(artifact: FirmwareArtifact): Boolean =
        (artifact.protocol ?: UploadProtocol.fromFqbn(artifact.boardFqbn)) == UploadProtocol.AVR_AVR109

    override suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult = coroutineScope {
        val reader = SerialByteReader()
        val pump = launch { transport.incoming.collect { reader.feed(it) } }
        val result = try {
            val image = try {
                artifact.avrImage()
            } catch (e: IllegalArgumentException) {
                throw UploadAbort(AppError.Validation("bytes", "upload.bad_hex", e.message))
            }
            if (image.isEmpty()) throw UploadAbort(AppError.Validation("bytes", "upload.empty_artifact"))

            onEvent(UploadEvent.Started(image.size, protocol))
            onEvent(UploadEvent.Handshaking)
            reader.drain()
            write(transport, byteArrayOf('S'.code.toByte()))
            reader.readExactly(7, HANDSHAKE_TIMEOUT_MS)
                ?: throw UploadAbort(AppError.Device(DeviceKind.NOT_FOUND, "Caterina bootloader not responding. Double-tap RESET and retry."))

            write(transport, byteArrayOf('b'.code.toByte()))
            val blockInfo = reader.readExactly(3, RESPONSE_TIMEOUT_MS)
            val blockSize = if (blockInfo != null && blockInfo[0] == 'Y'.code.toByte()) {
                ((blockInfo[1].toInt() and 0xFF) shl 8) or (blockInfo[2].toInt() and 0xFF)
            } else {
                DEFAULT_BLOCK
            }.coerceIn(2, 1024)

            command(reader, transport, byteArrayOf('P'.code.toByte()))
            command(reader, transport, byteArrayOf('e'.code.toByte()), ERASE_TIMEOUT_MS)

            var offset = 0
            while (offset < image.size) {
                coroutineContext.ensureActive()
                val end = minOf(offset + blockSize, image.size)
                var block = image.copyOfRange(offset, end)
                if (block.size % 2 != 0) block += 0xFF.toByte()
                val word = offset / 2
                command(reader, transport, byteArrayOf('A'.code.toByte(), (word ushr 8).toByte(), word.toByte()))
                command(
                    reader,
                    transport,
                    byteArrayOf('B'.code.toByte(), (block.size ushr 8).toByte(), block.size.toByte(), 'F'.code.toByte()) + block,
                )
                offset = end
                onEvent(UploadEvent.Progress(offset, image.size))
            }
            command(reader, transport, byteArrayOf('L'.code.toByte()))
            onEvent(UploadEvent.Rebooting)
            command(reader, transport, byteArrayOf('E'.code.toByte()))
            onEvent(UploadEvent.Succeeded(image.size))
            UploadResult.Success(image.size)
        } catch (e: UploadAbort) {
            onEvent(UploadEvent.Failed(e.error))
            UploadResult.Failure(e.error)
        } finally {
            pump.cancel()
            reader.close()
        }
        result
    }

    private suspend fun write(transport: SerialTransport, bytes: ByteArray) {
        val written = transport.write(bytes)
        if (written is AppResult.Failure) throw UploadAbort(written.error)
    }

    /** Sends [bytes] and expects the bootloader's carriage-return acknowledgement. */
    private suspend fun command(
        reader: SerialByteReader,
        transport: SerialTransport,
        bytes: ByteArray,
        timeoutMs: Long = RESPONSE_TIMEOUT_MS,
    ) {
        write(transport, bytes)
        val ack = reader.read(timeoutMs)
        if (ack != '\r'.code) {
            throw UploadAbort(AppError.Device(DeviceKind.IO, "AVR109 '${bytes[0].toInt().toChar()}' not acknowledged"))
        }
    }

    companion object {
        private const val DEFAULT_BLOCK = 128
        private const val HANDSHAKE_TIMEOUT_MS = 1500L
        private const val RESPONSE_TIMEOUT_MS = 1000L
        private const val ERASE_TIMEOUT_MS = 10_000L
    }
}
