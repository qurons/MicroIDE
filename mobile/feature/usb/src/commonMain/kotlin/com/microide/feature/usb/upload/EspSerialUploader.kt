package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.SerialTransport
import com.microide.feature.usb.serial.lineControl
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Espressif chip family as seen by the ROM loader (differences in status length and commands). */
enum class EspChip(val displayName: String, val bootloaderOffset: Int, val usesSpiAttach: Boolean, val encryptedFlashBeginField: Boolean) {
    ESP8266("ESP8266", 0x0, usesSpiAttach = false, encryptedFlashBeginField = false),
    ESP32("ESP32", 0x1000, usesSpiAttach = true, encryptedFlashBeginField = false),
    ESP32S3("ESP32-S3", 0x0, usesSpiAttach = true, encryptedFlashBeginField = true),
    ESP32C3("ESP32-C3", 0x0, usesSpiAttach = true, encryptedFlashBeginField = true),
    ;

    /** ROM responses end with 2 status bytes on ESP8266, 4 on ESP32 and newer. */
    val statusLength: Int get() = if (this == ESP8266) 2 else 4

    companion object {
        fun fromFqbn(fqbn: String): EspChip {
            val board = fqbn.substringAfterLast(':').lowercase()
            return when {
                fqbn.startsWith("esp8266") -> ESP8266
                board.contains("s3") -> ESP32S3
                board.contains("c3") -> ESP32C3
                else -> ESP32
            }
        }
    }
}

/**
 * Espressif ROM serial-bootloader uploader (esptool protocol, no stub), MI-124 + offline build spec Step 4.
 *
 * Packets are SLIP framed (`0xC0 … 0xC0`). Request: `<u8 0x00><u8 op><u16 len><u32 checksum><data>`;
 * response: `<u8 0x01><u8 op><u16 len><u32 value><data… status error …>`.
 * Flow: reset into bootloader (DTR/RTS, classic or USB-JTAG-Serial sequence) → SYNC → SPI_ATTACH →
 * SPI_SET_PARAMS → optional CHANGE_BAUDRATE → for every region FLASH_BEGIN / FLASH_DATA* (+ SPI_FLASH_MD5
 * verify when [md5] is supplied) → hard reset via RTS (or FLASH_END reboot without line control).
 *
 * Multi-image uploads come from [FirmwareArtifact.regions] (bootloader, partitions, boot_app0, app).
 */
class EspSerialUploader(
    /** Host MD5 implementation used to verify each region against the ROM's SPI_FLASH_MD5; null skips verify. */
    private val md5: ((ByteArray) -> ByteArray)? = null,
    /** Flash size in bytes passed to SPI_SET_PARAMS. */
    private val flashSizeBytes: Int = 4 * 1024 * 1024,
) : FirmwareUploader {

    override val protocol: UploadProtocol = UploadProtocol.ESP_SERIAL

    override fun supports(artifact: FirmwareArtifact): Boolean =
        (artifact.protocol ?: UploadProtocol.fromFqbn(artifact.boardFqbn)) == UploadProtocol.ESP_SERIAL

    override suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult = coroutineScope {
        val reader = SlipReader()
        val pump = launch { transport.incoming.collect { reader.feed(it) } }
        val chip = EspChip.fromFqbn(artifact.boardFqbn)
        val result = try {
            options.validate().let { if (it is AppResult.Failure) throw UploadAbort(it.error) }
            val regions = artifact.regions.ifEmpty {
                listOf(FlashRegion(options.flashAddress.toInt(), artifact.fileName, artifact.bytes))
            }
            if (regions.all { it.bytes.isEmpty() }) throw UploadAbort(AppError.Validation("bytes", "upload.empty_artifact"))
            val total = regions.sumOf { it.bytes.size }

            onEvent(UploadEvent.Started(total, protocol))
            onEvent(UploadEvent.Handshaking)
            connect(reader, transport, chip, artifact.boardFqbn, options.resetBeforeUpload)
            if (chip.usesSpiAttach) {
                request(reader, transport, chip, OP_SPI_ATTACH, ByteArray(8))
            }
            request(
                reader, transport, chip, OP_SPI_SET_PARAMS,
                le32(0) + le32(flashSizeBytes) + le32(64 * 1024) + le32(4 * 1024) + le32(256) + le32(0xFFFF),
            )
            changeBaud(reader, transport, chip, options.baudRate)

            var sent = 0
            for (region in regions.filter { it.bytes.isNotEmpty() }) {
                writeRegion(reader, transport, chip, region) { regionSent ->
                    onEvent(UploadEvent.Progress(sent + regionSent, total))
                }
                sent += region.bytes.size
                if (options.verify && md5 != null) {
                    onEvent(UploadEvent.Verifying)
                    verifyRegion(reader, transport, chip, region)
                }
            }

            onEvent(UploadEvent.Rebooting)
            hardReset(reader, transport, chip)
            onEvent(UploadEvent.Succeeded(total))
            UploadResult.Success(total)
        } catch (e: UploadAbort) {
            onEvent(UploadEvent.Failed(e.error))
            UploadResult.Failure(e.error)
        } finally {
            pump.cancel()
            reader.close()
        }
        result
    }

    // ---- connection ---------------------------------------------------------------------------------

    private suspend fun connect(reader: SlipReader, transport: SerialTransport, chip: EspChip, fqbn: String, reset: Boolean) {
        val lines = transport.lineControl
        repeat(CONNECT_ATTEMPTS) { attempt ->
            if (reset && lines != null) {
                // Alternate esptool's classic (USB-UART bridge) and USB-JTAG-Serial (native S3/C3 USB) sequences.
                if (attempt % 2 == 0 || chip == EspChip.ESP32 || chip == EspChip.ESP8266) {
                    lines.setDtr(false); lines.setRts(true); delay(100)
                    lines.setDtr(true); lines.setRts(false); delay(50)
                    lines.setDtr(false)
                } else {
                    lines.setRts(false); lines.setDtr(false); delay(100)
                    lines.setDtr(true); lines.setRts(false); delay(100)
                    lines.setRts(true); lines.setDtr(false); lines.setRts(true); delay(100)
                    lines.setDtr(false); lines.setRts(false)
                }
                lines.setBaudRate(ROM_BAUD)
            }
            delay(50)
            reader.drain()
            repeat(SYNC_TRIES_PER_RESET) {
                transport.write(slip(command(OP_SYNC, SYNC_PAYLOAD, 0)))
                val reply = reader.next(SYNC_TIMEOUT_MS)
                if (reply != null && reply.size >= 8 && reply[0].toInt() == 0x01 && reply[1].toInt() == OP_SYNC) {
                    // The ROM answers each SYNC up to 8 times; swallow the extra replies.
                    delay(100)
                    reader.drain()
                    return
                }
            }
        }
        throw UploadAbort(
            AppError.Device(
                DeviceKind.NOT_FOUND,
                "${chip.displayName} ROM bootloader not responding ($fqbn). Hold BOOT, tap RESET, then retry.",
            ),
        )
    }

    private suspend fun changeBaud(reader: SlipReader, transport: SerialTransport, chip: EspChip, baud: Int) {
        val lines = transport.lineControl ?: return
        if (baud == ROM_BAUD || chip == EspChip.ESP8266) return
        request(reader, transport, chip, OP_CHANGE_BAUDRATE, le32(baud) + le32(0))
        if (!lines.setBaudRate(baud)) {
            // Port could not follow; go back so the session stays usable.
            request(reader, transport, chip, OP_CHANGE_BAUDRATE, le32(ROM_BAUD) + le32(baud))
        }
        delay(50)
        reader.drain()
    }

    // ---- flashing -----------------------------------------------------------------------------------

    private suspend fun writeRegion(
        reader: SlipReader,
        transport: SerialTransport,
        chip: EspChip,
        region: FlashRegion,
        onProgress: (Int) -> Unit,
    ) {
        val size = region.bytes.size
        val blocks = (size + BLOCK_SIZE - 1) / BLOCK_SIZE
        val eraseSize = if (chip == EspChip.ESP8266) esp8266EraseSize(region.offset, size) else size
        var begin = le32(eraseSize) + le32(blocks) + le32(BLOCK_SIZE) + le32(region.offset)
        if (chip.encryptedFlashBeginField) begin += le32(0)
        val eraseTimeout = maxOf(DEFAULT_TIMEOUT_MS, (size.toLong() * ERASE_MS_PER_MB) / (1024 * 1024))
        request(reader, transport, chip, OP_FLASH_BEGIN, begin, timeoutMs = eraseTimeout)

        for (seq in 0 until blocks) {
            coroutineContext.ensureActive()
            val from = seq * BLOCK_SIZE
            val block = ByteArray(BLOCK_SIZE) { 0xFF.toByte() }
            region.bytes.copyInto(block, 0, from, minOf(from + BLOCK_SIZE, size))
            val data = le32(block.size) + le32(seq) + le32(0) + le32(0) + block
            request(reader, transport, chip, OP_FLASH_DATA, data, checksum = espChecksum(block), timeoutMs = BLOCK_TIMEOUT_MS)
            onProgress(minOf(from + BLOCK_SIZE, size))
        }
    }

    private suspend fun verifyRegion(reader: SlipReader, transport: SerialTransport, chip: EspChip, region: FlashRegion) {
        val hash = md5 ?: return
        val reply = request(
            reader, transport, chip, OP_SPI_FLASH_MD5,
            le32(region.offset) + le32(region.bytes.size) + le32(0) + le32(0),
            timeoutMs = maxOf(DEFAULT_TIMEOUT_MS, region.bytes.size.toLong() * 8 / 1024),
        )
        val expected = hash(region.bytes).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        // ROM loader returns the digest as 32 ASCII hex characters.
        val actual = reply.copyOfRange(0, minOf(32, reply.size)).decodeToString().lowercase()
        if (actual != expected) {
            throw UploadAbort(AppError.Device(DeviceKind.IO, "MD5 mismatch for ${region.name} @0x${region.offset.toString(16)}"))
        }
    }

    private suspend fun hardReset(reader: SlipReader, transport: SerialTransport, chip: EspChip) {
        val lines = transport.lineControl
        if (lines == null) {
            // No modem lines: ask the ROM to run the new firmware.
            runCatching { request(reader, transport, chip, OP_FLASH_END, le32(0)) }
            return
        }
        // Leave the loader cleanly (stay in loader), then pulse EN via RTS like esptool's --after hard_reset.
        runCatching {
            var begin = le32(0) + le32(0) + le32(BLOCK_SIZE) + le32(0)
            if (chip.encryptedFlashBeginField) begin += le32(0)
            request(reader, transport, chip, OP_FLASH_BEGIN, begin)
            request(reader, transport, chip, OP_FLASH_END, le32(1))
        }
        lines.setDtr(false)
        lines.setRts(true)
        delay(100)
        lines.setRts(false)
    }

    // ---- packets ------------------------------------------------------------------------------------

    /** Sends a command and returns the response payload without the trailing status bytes. */
    private suspend fun request(
        reader: SlipReader,
        transport: SerialTransport,
        chip: EspChip,
        op: Int,
        data: ByteArray,
        checksum: Int = 0,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): ByteArray {
        val written = transport.write(slip(command(op, data, checksum)))
        if (written is AppResult.Failure) throw UploadAbort(written.error)
        while (true) {
            val packet = reader.next(timeoutMs)
                ?: throw UploadAbort(AppError.Device(DeviceKind.IO, "no response to command 0x${op.toString(16)}"))
            if (packet.size < 8 || packet[0].toInt() != 0x01 || (packet[1].toInt() and 0xFF) != op) continue
            val length = packet.readShortAt(2)
            val payload = packet.copyOfRange(8, minOf(packet.size, 8 + length))
            if (payload.size < chip.statusLength) {
                throw UploadAbort(AppError.Device(DeviceKind.IO, "short response to 0x${op.toString(16)}"))
            }
            val statusAt = payload.size - chip.statusLength
            val status = payload[statusAt].toInt() and 0xFF
            val error = payload[statusAt + 1].toInt() and 0xFF
            if (status != 0) {
                throw UploadAbort(
                    AppError.Device(DeviceKind.IO, "ROM error 0x${error.toString(16)} on command 0x${op.toString(16)}"),
                )
            }
            return payload.copyOfRange(0, statusAt)
        }
    }

    /** Line-oriented SLIP packet reader. */
    private class SlipReader {
        private val packets = Channel<ByteArray>(Channel.UNLIMITED)
        private val decoder = SlipCodec.Decoder()

        fun feed(chunk: ByteArray) {
            decoder.feed(chunk).forEach { packets.trySend(it) }
        }

        suspend fun next(timeoutMs: Long): ByteArray? = withTimeoutOrNull(timeoutMs) { packets.receive() }

        fun drain() {
            while (packets.tryReceive().isSuccess) Unit
            decoder.reset()
        }

        fun close() {
            packets.close()
        }
    }

    companion object {
        internal const val OP_FLASH_BEGIN = 0x02
        internal const val OP_FLASH_DATA = 0x03
        internal const val OP_FLASH_END = 0x04
        internal const val OP_SYNC = 0x08
        internal const val OP_SPI_SET_PARAMS = 0x0B
        internal const val OP_SPI_ATTACH = 0x0D
        internal const val OP_CHANGE_BAUDRATE = 0x0F
        internal const val OP_SPI_FLASH_MD5 = 0x13
        internal const val BLOCK_SIZE = 0x400
        internal const val ROM_BAUD = 115_200
        private const val CONNECT_ATTEMPTS = 6
        private const val SYNC_TRIES_PER_RESET = 5
        private const val SYNC_TIMEOUT_MS = 100L
        private const val DEFAULT_TIMEOUT_MS = 3_000L
        private const val BLOCK_TIMEOUT_MS = 5_000L
        private const val ERASE_MS_PER_MB = 30_000L

        internal val SYNC_PAYLOAD: ByteArray =
            byteArrayOf(0x07, 0x07, 0x12, 0x20) + ByteArray(32) { 0x55 }

        /** `<u8 0><u8 op><u16 len><u32 checksum><data>`. */
        internal fun command(op: Int, data: ByteArray, checksum: Int): ByteArray {
            val packet = ByteArray(8 + data.size)
            packet[0] = 0
            packet[1] = op.toByte()
            packet.writeShortAt(2, data.size)
            packet.writeIntAt(4, checksum)
            data.copyInto(packet, 8)
            return packet
        }

        /** SLIP frame with leading and trailing END, as esptool writes it. */
        internal fun slip(packet: ByteArray): ByteArray =
            byteArrayOf(SlipCodec.END) + SlipCodec.encode(packet)

        internal fun le32(value: Int): ByteArray = ByteArray(4).also { it.writeIntAt(0, value) }

        /** ESP8266 ROM erase-size workaround (esptool `get_erase_size`). */
        internal fun esp8266EraseSize(offset: Int, size: Int): Int {
            val sectorsPerBlock = 16
            val sectorSize = 4096
            val numSectors = (size + sectorSize - 1) / sectorSize
            val startSector = offset / sectorSize
            var headSectors = sectorsPerBlock - (startSector % sectorsPerBlock)
            if (numSectors < headSectors) headSectors = numSectors
            return if (numSectors < 2 * headSectors) {
                (numSectors + 1) / 2 * sectorSize
            } else {
                (numSectors - headSectors) * sectorSize
            }
        }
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
internal fun espChecksum(data: ByteArray): Int {
    var checksum = 0xEF
    for (byte in data) checksum = checksum xor (byte.toInt() and 0xFF)
    return checksum
}

/** Kept for existing callers/tests. */
internal fun xorChecksum(data: ByteArray): Int = espChecksum(data)
