package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Espressif serial-bootloader firmware uploader (MI-124). Implements the real SLIP command/response state
 * machine over a [SerialTransport]: `sync → flash_begin → flash_write* → flash_end(reboot)`, with XOR
 * checksums on flash blocks and status checking on every response. The wire format follows esptool
 * (request header `<BBHIII>` = 16 bytes, response header `<BBHII>` = 12 bytes, both SLIP framed).
 *
 * It is exercised against [FakeEspDevice] in unit tests (no hardware here); byte-exact compatibility with a
 * real ESP32-S3 ROM bootloader is validated in MI-155.
 */
class EspSerialUploader : FirmwareUploader {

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
            onEvent(UploadEvent.Started(total, protocol))

            onEvent(UploadEvent.Handshaking)
            sync(reader, transport)

            val handle = flashBegin(reader, transport, total, options)
            writeFlash(reader, transport, artifact, options, handle, onEvent)

            flashEnd(reader, transport, reboot = true)
            onEvent(UploadEvent.Verifying)
            onEvent(UploadEvent.Rebooting)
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

    // ---- protocol steps -------------------------------------------------

    private suspend fun sync(reader: SlipResponseReader, transport: SerialTransport) {
        val syncData = ByteArray(36).also {
            it[0] = 0x07
            it[1] = 0x07
            for (i in 2 until it.size) it[i] = 0x12
        }
        repeat(SYNC_ATTEMPTS) {
            transport.write(SlipCodec.encodeRaw(command(OP_SYNC, 0, syncData, 0)))
            val replied = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                try {
                    reader.awaitSlip()
                    true
                } catch (e: ResponseException) {
                    false // malformed reply → retry
                }
            } ?: false
            if (replied) return
        }
        throw UploadException(AppError.Device(DeviceKind.NOT_FOUND, "ESP bootloader is not responding to SYNC"))
    }

    private suspend fun flashBegin(
        reader: SlipResponseReader,
        transport: SerialTransport,
        total: Int,
        options: UploadOptions,
    ): Int {
        val data = ByteArray(12).also {
            it.writeIntAt(0, total)
            it.writeIntAt(4, options.chunkSize)
            it.writeIntAt(8, options.flashAddress.toInt())
        }
        val response = request(reader, transport, OP_FLASH_BEGIN, total, data, 0)
        return response.value
    }

    private suspend fun writeFlash(
        reader: SlipResponseReader,
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        handle: Int,
        onEvent: (UploadEvent) -> Unit,
    ) {
        val block = options.chunkSize
        var offset = 0
        var seq = 0
        while (offset < artifact.bytes.size) {
            if (!coroutineContext.isActive) throw UploadException(AppError.Device(DeviceKind.DISCONNECTED, "cancelled"))
            val end = minOf(offset + block, artifact.bytes.size)
            val chunk = artifact.bytes.copyOfRange(offset, end)
            val data = ByteArray(16 + chunk.size).also {
                it.writeIntAt(0, chunk.size)
                it.writeIntAt(4, seq)
                it.writeIntAt(8, offset)
                it.writeIntAt(12, handle)
                chunk.copyInto(it, 16)
            }
            request(reader, transport, OP_FLASH_WRITE, chunk.size, data, xorChecksum(chunk))
            offset = end
            seq++
            onEvent(UploadEvent.Progress(offset, artifact.bytes.size))
        }
    }

    private suspend fun flashEnd(reader: SlipResponseReader, transport: SerialTransport, reboot: Boolean) {
        val data = ByteArray(4).also { it.writeIntAt(0, if (reboot) 1 else 0) }
        request(reader, transport, OP_FLASH_END, 0, data, 0)
    }

    private suspend fun request(
        reader: SlipResponseReader,
        transport: SerialTransport,
        op: Int,
        value: Int,
        data: ByteArray,
        checksum: Int,
    ): Response {
        transport.write(SlipCodec.encodeRaw(command(op, value, data, checksum)))
        return parse(reader.awaitSlip())
    }

    // ---- framing helpers ------------------------------------------------

    private fun command(op: Int, value: Int, data: ByteArray, checksum: Int): ByteArray {
        val packet = ByteArray(16 + data.size)
        packet[0] = 0
        packet[1] = op.toByte()
        packet.writeShortAt(2, data.size)
        packet.writeIntAt(4, value)
        packet.writeIntAt(8, checksum)
        packet.writeIntAt(12, 0)
        data.copyInto(packet, 16)
        return packet
    }

    private fun parse(packet: ByteArray): Response {
        if (packet.size < 12) throw ResponseException(missing = true)
        if (packet[0].toInt() and 0xFF != DIRECTION_RESPONSE) throw ResponseException(missing = true)
        val size = packet.readShortAt(2)
        val value = packet.readIntAt(4)
        val status = packet.readIntAt(8)
        if (status != 0) {
            throw UploadException(AppError.Device(DeviceKind.IO, "bootloader error status=$status"))
        }
        val data = if (packet.size >= 12 + size) packet.copyOfRange(12, 12 + size) else ByteArray(0)
        return Response(value, data)
    }

    private class Response(val value: Int, val data: ByteArray)
    private class UploadException(val error: AppError) : RuntimeException()
    private class ResponseException(val missing: Boolean) : RuntimeException()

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

        suspend fun awaitSlip(): ByteArray = channel.receive()

        fun close() = channel.close()
    }

    companion object {
        private const val OP_FLASH_BEGIN = 0x02
        private const val OP_FLASH_WRITE = 0x03
        private const val OP_FLASH_END = 0x05
        private const val OP_SYNC = 0x08
        private const val DIRECTION_RESPONSE = 0x01
        private const val SYNC_ATTEMPTS = 5
        private const val SYNC_TIMEOUT_MS = 1000L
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
