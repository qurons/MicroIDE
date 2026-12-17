package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-memory emulator of the Espressif ROM serial bootloader (esptool protocol). Decodes SLIP framed
 * requests (`<0x00 op len16 checksum32 data>`), validates FLASH_DATA checksums and sequence numbers, keeps
 * an emulated flash so tests can assert exactly what was written where, and answers like the ESP32 ROM
 * (4 trailing status bytes). Failure knobs exercise the error paths.
 */
class FakeEspDevice(
    private val failSync: Boolean = false,
    private val failWriteStatus: Int = 0,
    private val md5: ((ByteArray) -> ByteArray)? = null,
) : SerialTransport {

    override val isOpen: Boolean = true

    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 1024)
    override val incoming: Flow<ByteArray> = _incoming.asSharedFlow()
    private val decoder = SlipCodec.Decoder()

    override suspend fun open(settings: SerialSettings): AppResult<Unit> = AppResult.success(Unit)
    override suspend fun close() = Unit

    val flash = HashMap<Int, Byte>()
    var syncCount = 0
        private set
    var attachCount = 0
        private set
    var beginCount = 0
        private set
    var writeCount = 0
        private set
    var endCount = 0
        private set
    var totalBytesWritten = 0
        private set
    var allChecksumsValid = true
        private set
    var lastBeginLength = 0
        private set

    private var writeBase = 0
    private var expectedSeq = 0

    override suspend fun write(bytes: ByteArray): AppResult<Unit> {
        for (packet in decoder.feed(bytes)) handle(packet)
        return AppResult.success(Unit)
    }

    private fun handle(packet: ByteArray) {
        if (packet.size < 8 || packet[0].toInt() != 0) return
        val op = packet[1].toInt() and 0xFF
        val length = packet.readShortAt(2)
        val checksum = packet.readIntAt(4)
        val data = packet.copyOfRange(8, 8 + length)
        when (op) {
            EspSerialUploader.OP_SYNC -> {
                syncCount++
                if (!failSync) respond(op)
            }
            EspSerialUploader.OP_SPI_ATTACH -> { attachCount++; respond(op) }
            EspSerialUploader.OP_SPI_SET_PARAMS -> respond(op)
            EspSerialUploader.OP_FLASH_BEGIN -> {
                beginCount++
                lastBeginLength = data.size
                writeBase = data.readIntAt(12)
                expectedSeq = 0
                respond(op)
            }
            EspSerialUploader.OP_FLASH_DATA -> {
                writeCount++
                val size = data.readIntAt(0)
                val seq = data.readIntAt(4)
                val block = data.copyOfRange(16, 16 + size)
                if (checksum != espChecksum(block) || seq != expectedSeq) allChecksumsValid = false
                block.forEachIndexed { i, b -> flash[writeBase + seq * size + i] = b }
                totalBytesWritten += size
                expectedSeq++
                respond(op, status = failWriteStatus)
            }
            EspSerialUploader.OP_FLASH_END -> { endCount++; respond(op) }
            EspSerialUploader.OP_SPI_FLASH_MD5 -> {
                val address = data.readIntAt(0)
                val size = data.readIntAt(4)
                val content = ByteArray(size) { flash[address + it] ?: 0xFF.toByte() }
                val hex = (md5 ?: return respond(op, status = 1))(content)
                    .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                respond(op, payload = hex.encodeToByteArray())
            }
            else -> respond(op, status = 1)
        }
    }

    fun read(address: Int, size: Int): ByteArray = ByteArray(size) { flash[address + it] ?: 0xFF.toByte() }

    private fun respond(op: Int, status: Int = 0, payload: ByteArray = ByteArray(0)) {
        val data = payload + byteArrayOf(if (status != 0) 1 else 0, status.toByte(), 0, 0)
        val packet = ByteArray(8 + data.size)
        packet[0] = 0x01
        packet[1] = op.toByte()
        packet.writeShortAt(2, data.size)
        data.copyInto(packet, 8)
        _incoming.tryEmit(byteArrayOf(SlipCodec.END) + SlipCodec.encode(packet))
    }
}
