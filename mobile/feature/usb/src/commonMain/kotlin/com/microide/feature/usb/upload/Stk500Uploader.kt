package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * STK500 v1 uploader — avrdude's `arduino` programmer (Optiboot on Uno/Nano, ATmegaBOOT on Pro Mini and
 * Duemilanove). Wire protocol, every command terminated by `CRC_EOP` (0x20) and answered `INSYNC OK`:
 *
 * ```
 * auto-reset (DTR pulse) → GET_SYNC 0x30 → ENTER_PROGMODE 0x50
 *   per page: LOAD_ADDRESS 0x55 <lo> <hi> (word address) → PROG_PAGE 0x64 <hi> <lo> 'F' <data>
 *   [verify: LOAD_ADDRESS → READ_PAGE 0x74 <hi> <lo> 'F' → INSYNC <data> OK]
 * LEAVE_PROGMODE 0x51
 * ```
 *
 * [artifact] may be Intel HEX text or a raw binary. [pageSize] is the MCU flash page (128 B on ATmega328P).
 */
class Stk500Uploader(private val pageSize: Int = 128) : FirmwareUploader {

    override val protocol: UploadProtocol = UploadProtocol.AVR_STK500

    override fun supports(artifact: FirmwareArtifact): Boolean =
        (artifact.protocol ?: UploadProtocol.fromFqbn(artifact.boardFqbn)) == UploadProtocol.AVR_STK500

    override suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult = coroutineScope {
        val reader = SerialByteReader()
        val pump = launch { transport.incoming.collect { reader.feed(it) } }
        val result = try {
            options.validate().let { if (it is AppResult.Failure) throw UploadAbort(it.error) }
            val image = try {
                artifact.avrImage()
            } catch (e: IllegalArgumentException) {
                throw UploadAbort(AppError.Validation("bytes", "upload.bad_hex", e.message))
            }
            if (image.isEmpty()) throw UploadAbort(AppError.Validation("bytes", "upload.empty_artifact"))

            onEvent(UploadEvent.Started(image.size, protocol))
            onEvent(UploadEvent.Handshaking)
            if (options.resetBeforeUpload) AvrReset.pulse(transport)
            sync(reader, transport)
            command(reader, transport, byteArrayOf(STK_ENTER_PROGMODE))

            var offset = 0
            while (offset < image.size) {
                coroutineContext.ensureActive()
                val end = minOf(offset + pageSize, image.size)
                val page = image.copyOfRange(offset, end)
                loadAddress(reader, transport, offset / 2)
                command(
                    reader,
                    transport,
                    byteArrayOf(STK_PROG_PAGE, (page.size ushr 8).toByte(), page.size.toByte(), 'F'.code.toByte()) + page,
                )
                offset = end
                onEvent(UploadEvent.Progress(offset, image.size))
            }

            if (options.verify) {
                onEvent(UploadEvent.Verifying)
                verify(reader, transport, image)
            }
            command(reader, transport, byteArrayOf(STK_LEAVE_PROGMODE))
            onEvent(UploadEvent.Rebooting)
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

    private suspend fun sync(reader: SerialByteReader, transport: SerialTransport) {
        repeat(SYNC_ATTEMPTS) {
            reader.drain()
            transport.write(byteArrayOf(STK_GET_SYNC, CRC_EOP))
            if (reader.read(SYNC_TIMEOUT_MS) == STK_INSYNC && reader.read(SYNC_TIMEOUT_MS) == STK_OK) {
                // Optiboot may answer several queued GET_SYNCs; drop the extras.
                delay(20)
                reader.drain()
                return
            }
        }
        throw UploadAbort(
            AppError.Device(DeviceKind.NOT_FOUND, "Bootloader not responding (STK500v1 GET_SYNC). Check board/baud or press RESET."),
        )
    }

    private suspend fun loadAddress(reader: SerialByteReader, transport: SerialTransport, wordAddress: Int) {
        command(reader, transport, byteArrayOf(STK_LOAD_ADDRESS, wordAddress.toByte(), (wordAddress ushr 8).toByte()))
    }

    private suspend fun verify(reader: SerialByteReader, transport: SerialTransport, image: ByteArray) {
        var offset = 0
        while (offset < image.size) {
            val end = minOf(offset + pageSize, image.size)
            val length = end - offset
            loadAddress(reader, transport, offset / 2)
            transport.write(byteArrayOf(STK_READ_PAGE, (length ushr 8).toByte(), length.toByte(), 'F'.code.toByte(), CRC_EOP))
            expect(reader, STK_INSYNC)
            val data = reader.readExactly(length, RESPONSE_TIMEOUT_MS)
                ?: throw UploadAbort(AppError.Device(DeviceKind.IO, "verify read timed out at 0x${offset.toString(16)}"))
            expect(reader, STK_OK)
            for (i in 0 until length) {
                if (data[i] != image[offset + i]) {
                    throw UploadAbort(AppError.Device(DeviceKind.IO, "verify mismatch at 0x${(offset + i).toString(16)}"))
                }
            }
            offset = end
        }
    }

    private suspend fun command(reader: SerialByteReader, transport: SerialTransport, body: ByteArray) {
        val written = transport.write(body + CRC_EOP)
        if (written is AppResult.Failure) throw UploadAbort(written.error)
        expect(reader, STK_INSYNC)
        expect(reader, STK_OK)
    }

    private suspend fun expect(reader: SerialByteReader, value: Int) {
        val got = reader.read(RESPONSE_TIMEOUT_MS)
        if (got != value) {
            val shown = if (got < 0) "timeout" else "0x" + got.toString(16).padStart(2, '0')
            throw UploadAbort(AppError.Device(DeviceKind.IO, "bootloader out of sync (expected 0x${value.toString(16)}, got $shown)"))
        }
    }

    companion object {
        internal const val STK_GET_SYNC: Byte = 0x30
        internal const val STK_ENTER_PROGMODE: Byte = 0x50
        internal const val STK_LEAVE_PROGMODE: Byte = 0x51
        internal const val STK_LOAD_ADDRESS: Byte = 0x55
        internal const val STK_PROG_PAGE: Byte = 0x64
        internal const val STK_READ_PAGE: Byte = 0x74
        internal const val CRC_EOP: Byte = 0x20
        internal const val STK_INSYNC = 0x14
        internal const val STK_OK = 0x10
        private const val SYNC_ATTEMPTS = 10
        private const val SYNC_TIMEOUT_MS = 300L
        private const val RESPONSE_TIMEOUT_MS = 1000L
    }
}
