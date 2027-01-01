package com.microide.feature.usb.upload

import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class AvrProtocolsTest {

    /** STK500v2 (Mega 2560 wiring bootloader) emulator. */
    private class FakeMegaBootloader : SerialTransport {
        override val isOpen = true
        private val out = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
        override val incoming: Flow<ByteArray> = out.asSharedFlow()
        override suspend fun open(settings: SerialSettings): AppResult<Unit> = AppResult.success(Unit)
        override suspend fun close() = Unit
        val flash = ByteArray(256 * 1024) { 0xFF.toByte() }
        var address = 0
        var extendedSeen = false

        override suspend fun write(bytes: ByteArray): AppResult<Unit> {
            val seq = bytes[1].toInt() and 0xFF
            val size = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
            val body = bytes.copyOfRange(5, 5 + size)
            when (body[0].toInt()) {
                0x06 -> {
                    val raw = ((body[1].toInt() and 0xFF) shl 24) or ((body[2].toInt() and 0xFF) shl 16) or
                        ((body[3].toInt() and 0xFF) shl 8) or (body[4].toInt() and 0xFF)
                    extendedSeen = extendedSeen || raw < 0
                    address = (raw and 0x7FFFFFFF) * 2
                }
                0x13 -> {
                    val n = ((body[1].toInt() and 0xFF) shl 8) or (body[2].toInt() and 0xFF)
                    body.copyInto(flash, address, 10, 10 + n)
                }
            }
            out.tryEmit(Stk500v2Uploader.frame(seq, byteArrayOf(body[0], 0x00)))
            return AppResult.success(Unit)
        }
    }

    /** AVR109 / Caterina emulator. */
    private class FakeCaterina : SerialTransport {
        override val isOpen = true
        private val out = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
        override val incoming: Flow<ByteArray> = out.asSharedFlow()
        override suspend fun open(settings: SerialSettings): AppResult<Unit> = AppResult.success(Unit)
        override suspend fun close() = Unit
        val flash = ByteArray(32 * 1024) { 0xFF.toByte() }
        var erased = false
        private var address = 0

        override suspend fun write(bytes: ByteArray): AppResult<Unit> {
            val cr = byteArrayOf('\r'.code.toByte())
            when (bytes[0].toInt().toChar()) {
                'S' -> out.tryEmit("CATERIN".encodeToByteArray())
                'b' -> out.tryEmit(byteArrayOf('Y'.code.toByte(), 0, 128.toByte()))
                'e' -> { erased = true; out.tryEmit(cr) }
                'A' -> {
                    address = (((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)) * 2
                    out.tryEmit(cr)
                }
                'B' -> {
                    val n = ((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)
                    bytes.copyInto(flash, address, 4, 4 + n)
                    out.tryEmit(cr)
                }
                else -> out.tryEmit(cr)
            }
            return AppResult.success(Unit)
        }
    }

    @Test
    fun stk500v2FlashesMegaWithExtendedAddressing() = runTest(UnconfinedTestDispatcher()) {
        val image = ByteArray(140 * 1024) { (it * 13).toByte() }
        val device = FakeMegaBootloader()
        val result = Stk500v2Uploader().upload(device, FirmwareArtifact("arduino:avr:mega", "m.bin", image), UploadOptions()) { }
        assertIs<UploadResult.Success>(result)
        assertContentEquals(image, device.flash.copyOfRange(0, image.size))
        assertEquals(true, device.extendedSeen)
    }

    @Test
    fun avr109FlashesLeonardoAfterErase() = runTest(UnconfinedTestDispatcher()) {
        val image = ByteArray(1001) { (it * 3).toByte() }
        val device = FakeCaterina()
        val result = Avr109Uploader().upload(device, FirmwareArtifact("arduino:avr:leonardo", "l.bin", image), UploadOptions()) { }
        assertIs<UploadResult.Success>(result)
        assertEquals(true, device.erased)
        assertContentEquals(image, device.flash.copyOfRange(0, image.size))
    }

    @Test
    fun protocolIsResolvedPerBoard() {
        assertEquals(UploadProtocol.AVR_STK500, UploadProtocol.fromFqbn("arduino:avr:nano"))
        assertEquals(UploadProtocol.AVR_STK500V2, UploadProtocol.fromFqbn("arduino:avr:mega"))
        assertEquals(UploadProtocol.AVR_AVR109, UploadProtocol.fromFqbn("arduino:avr:leonardo"))
        assertEquals(UploadProtocol.ESP_SERIAL, UploadProtocol.fromFqbn("esp8266:esp8266:nodemcuv2"))
    }

    @Test
    fun megaAndLeonardoAcceptIntelHexArtifacts() = runTest(UnconfinedTestDispatcher()) {
        val hex = ":100000000C945C000C946E000C946E000C946E00CA\n:00000001FF\n".encodeToByteArray()
        val mega = FakeMegaBootloader()
        assertIs<UploadResult.Success>(Stk500v2Uploader().upload(mega, FirmwareArtifact("arduino:avr:mega", "m.hex", hex), UploadOptions()) { })
        assertEquals(0x0C, mega.flash[0].toInt())
        assertEquals(0x94.toByte(), mega.flash[1])
        val leo = FakeCaterina()
        assertIs<UploadResult.Success>(Avr109Uploader().upload(leo, FirmwareArtifact("arduino:avr:leonardo", "l.hex", hex), UploadOptions()) { })
        assertEquals(0x5C, leo.flash[2].toInt())
    }

    @Test
    fun brokenHexFailsWithoutTouchingTheBoard() = runTest(UnconfinedTestDispatcher()) {
        val mega = FakeMegaBootloader()
        val result = Stk500v2Uploader().upload(mega, FirmwareArtifact("arduino:avr:mega", "m.hex", ":0400000001020304F3\n".encodeToByteArray()), UploadOptions()) { }
        assertIs<UploadResult.Failure>(result)
    }

    @Test
    fun otherAvrBoardsKeepStk500v1() {
        assertEquals(UploadProtocol.AVR_STK500, UploadProtocol.fromFqbn("arduino:avr:uno"))
        assertEquals(UploadProtocol.AVR_STK500, UploadProtocol.fromFqbn("arduino:avr:unoch340g"))
        assertEquals(UploadProtocol.AVR_STK500, UploadProtocol.fromFqbn("arduino:avr:pro"))
        assertEquals(UploadProtocol.AVR_STK500V2, UploadProtocol.fromFqbn("arduino:avr:mega_ch340g"))
        assertEquals(UploadProtocol.AVR_STK500V2, UploadProtocol.fromFqbn("arduino:avr:mega:cpu=atmega2560"))
        assertEquals(UploadProtocol.AVR_AVR109, UploadProtocol.fromFqbn("arduino:avr:micro"))
    }
}
