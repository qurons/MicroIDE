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
 * STK500 v2 uploader — avrdude's `wiring` programmer for the Arduino Mega 2560 bootloader.
 *
 * Framing: `0x1B <seq> <len hi> <len lo> 0x0E <body…> <xor checksum>`; the answer echoes the command id
 * with `STATUS_CMD_OK` (0x00). Flow: SIGN_ON → ENTER_PROGMODE_ISP → (LOAD_ADDRESS, PROGRAM_FLASH_ISP)* →
 * LEAVE_PROGMODE_ISP. Addresses are word addresses; bit 31 selects extended addressing (> 128 KiB flash).
 */
class Stk500v2Uploader(private val pageSize: Int = 256) : FirmwareUploader {

    override val protocol: UploadProtocol = UploadProtocol.AVR_STK500V2

    override fun supports(artifact: FirmwareArtifact): Boolean =
        (artifact.protocol ?: UploadProtocol.fromFqbn(artifact.boardFqbn)) == UploadProtocol.AVR_STK500V2

    private var sequence = 0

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
            signOn(reader, transport)
            transact(
                reader, transport,
                byteArrayOf(CMD_ENTER_PROGMODE_ISP, 200.toByte(), 100, 25, 32, 0, 0x53, 3, 0xAC.toByte(), 0x53, 0, 0),
            )

            val extended = image.size > 128 * 1024
            var offset = 0
            while (offset < image.size) {
                coroutineContext.ensureActive()
                val end = minOf(offset + pageSize, image.size)
                val page = image.copyOfRange(offset, end)
                var address = offset / 2
                if (extended) address = address or (1 shl 31)
                transact(
                    reader, transport,
                    byteArrayOf(CMD_LOAD_ADDRESS, (address ushr 24).toByte(), (address ushr 16).toByte(), (address ushr 8).toByte(), address.toByte()),
                )
                transact(
                    reader, transport,
                    byteArrayOf(
                        CMD_PROGRAM_FLASH_ISP, (page.size ushr 8).toByte(), page.size.toByte(),
                        0xC1.toByte(), 0x0A, 0x40, 0x4C, 0x20, 0x00, 0x00,
                    ) + page,
                )
                offset = end
                onEvent(UploadEvent.Progress(offset, image.size))
            }
            transact(reader, transport, byteArrayOf(CMD_LEAVE_PROGMODE_ISP, 1, 1))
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

    private suspend fun signOn(reader: SerialByteReader, transport: SerialTransport) {
        repeat(SIGN_ON_ATTEMPTS) {
            reader.drain()
            val answer = runCatching { transact(reader, transport, byteArrayOf(CMD_SIGN_ON), SIGN_ON_TIMEOUT_MS) }.getOrNull()
            if (answer != null) return
        }
        throw UploadAbort(
            AppError.Device(DeviceKind.NOT_FOUND, "Mega bootloader not responding (STK500v2 SIGN_ON). Check board/baud or press RESET."),
        )
    }

    /** Sends one framed message and returns the answer body (status already checked). */
    private suspend fun transact(
        reader: SerialByteReader,
        transport: SerialTransport,
        body: ByteArray,
        timeoutMs: Long = RESPONSE_TIMEOUT_MS,
    ): ByteArray {
        val seq = sequence and 0xFF
        sequence++
        val written = transport.write(frame(seq, body))
        if (written is AppResult.Failure) throw UploadAbort(written.error)
        val answer = readFrame(reader, seq, timeoutMs)
        if (answer.size < 2 || answer[0] != body[0] || answer[1].toInt() != STATUS_CMD_OK) {
            throw UploadAbort(AppError.Device(DeviceKind.IO, "STK500v2 command 0x${(body[0].toInt() and 0xFF).toString(16)} failed"))
        }
        return answer
    }

    private suspend fun readFrame(reader: SerialByteReader, seq: Int, timeoutMs: Long): ByteArray {
        while (true) {
            val start = reader.read(timeoutMs)
            if (start < 0) throw UploadAbort(AppError.Device(DeviceKind.IO, "STK500v2 timeout"))
            if (start != MESSAGE_START) continue
            val header = reader.readExactly(4, timeoutMs) ?: throw UploadAbort(AppError.Device(DeviceKind.IO, "STK500v2 timeout"))
            val gotSeq = header[0].toInt() and 0xFF
            val size = ((header[1].toInt() and 0xFF) shl 8) or (header[2].toInt() and 0xFF)
            if (header[3].toInt() and 0xFF != TOKEN || size > 512) continue
            val body = reader.readExactly(size, timeoutMs) ?: throw UploadAbort(AppError.Device(DeviceKind.IO, "STK500v2 timeout"))
            val checksum = reader.read(timeoutMs)
            var expected = MESSAGE_START xor gotSeq xor (size ushr 8) xor (size and 0xFF) xor TOKEN
            for (b in body) expected = expected xor (b.toInt() and 0xFF)
            if (checksum != expected) throw UploadAbort(AppError.Device(DeviceKind.IO, "STK500v2 checksum error"))
            if (gotSeq != seq) continue
            return body
        }
    }

    companion object {
        private const val MESSAGE_START = 0x1B
        private const val TOKEN = 0x0E
        private const val STATUS_CMD_OK = 0x00
        private const val CMD_SIGN_ON: Byte = 0x01
        private const val CMD_LOAD_ADDRESS: Byte = 0x06
        private const val CMD_ENTER_PROGMODE_ISP: Byte = 0x10
        private const val CMD_LEAVE_PROGMODE_ISP: Byte = 0x11
        private const val CMD_PROGRAM_FLASH_ISP: Byte = 0x13
        private const val SIGN_ON_ATTEMPTS = 8
        private const val SIGN_ON_TIMEOUT_MS = 400L
        private const val RESPONSE_TIMEOUT_MS = 2000L

        internal fun frame(seq: Int, body: ByteArray): ByteArray {
            val out = ByteArray(body.size + 6)
            out[0] = MESSAGE_START.toByte()
            out[1] = seq.toByte()
            out[2] = (body.size ushr 8).toByte()
            out[3] = body.size.toByte()
            out[4] = TOKEN.toByte()
            body.copyInto(out, 5)
            var checksum = 0
            for (i in 0 until out.size - 1) checksum = checksum xor (out[i].toInt() and 0xFF)
            out[out.size - 1] = checksum.toByte()
            return out
        }
    }
}
