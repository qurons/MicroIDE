package com.microide.feature.usb.upload

import com.microide.feature.usb.serial.SerialSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class Stk500UploaderTest {

    private val firmware = FirmwareArtifact("arduino:avr:uno", "sketch.bin", ByteArray(300) { (it % 256).toByte() })

    @Test
    fun fullUploadPagesAndSucceeds() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader()
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader(0L, 0L).upload(device, firmware, UploadOptions(chunkSize = 128)) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(300, result.bytesSent)
        assertEquals(1, device.syncCount)
        assertEquals(1, device.enterProgModeCount)
        assertEquals(3, device.loadAddressCount) // 128 + 128 + 44
        assertEquals(listOf(0, 64, 128), device.programmedAddresses) // word addresses
        assertEquals(3, device.pageProgCount)
        assertEquals(1, device.leaveProgModeCount)
        assertEquals(300, device.totalPageBytes)
        assertContentEquals(firmware.bytes, device.programmedBytes.toByteArray())

        assertIs<UploadEvent.Started>(events.first())
        assertIs<UploadEvent.Succeeded>(events.last())
        assertEquals(listOf(128, 256, 300), events.filterIsInstance<UploadEvent.Progress>().map { it.sentBytes })
        assertTrue(events.any { it == UploadEvent.Handshaking })
        assertTrue(events.any { it == UploadEvent.Rebooting })
    }

    @Test
    fun intelHexArtifactIsDecodedToRawBinaryBeforeFlashing() = runTest(UnconfinedTestDispatcher()) {
        // 4 bytes at 0x0000: 0x0C, 0x94, 0x34, 0x00 (checksum = -(04+00+00+00+0C+94+34+00) & 0xFF = 0x28)
        val hexText = ":040000000C94340028\n:00000001FF\n"
        val hexArtifact = FirmwareArtifact("arduino:avr:uno", "sketch.hex", hexText.encodeToByteArray())
        val device = FakeArduinoBootloader()
        device.open(SerialSettings.DEFAULT)

        val result = Stk500Uploader(0L, 0L).upload(device, hexArtifact, UploadOptions(chunkSize = 128)) { }

        assertIs<UploadResult.Success>(result)
        assertEquals(4, result.bytesSent)
        assertContentEquals(byteArrayOf(0x0C, 0x94.toByte(), 0x34, 0x00), device.programmedBytes.toByteArray())
    }

    @Test
    fun corruptIntelHexFailsValidationBeforeTouchingBootloader() = runTest(UnconfinedTestDispatcher()) {
        val badHex = FirmwareArtifact("arduino:avr:uno", "bad.hex", ":040000000C943400FF\n:00000001FF\n".encodeToByteArray())
        val device = FakeArduinoBootloader()
        device.open(SerialSettings.DEFAULT)

        val result = Stk500Uploader(0L, 0L).upload(device, badHex, UploadOptions(chunkSize = 128)) { }

        assertIs<UploadResult.Failure>(result)
        assertEquals(0, device.syncCount)
    }

    @Test
    fun syncFailureFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader(failSync = true)
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader(0L, 0L).upload(device, firmware, UploadOptions(chunkSize = 128)) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(0, device.pageProgCount)
    }

    @Test
    fun pageStatusFailureFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader(failPageStatus = 0x11) // STK_FAILED
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader(0L, 0L).upload(device, firmware, UploadOptions(chunkSize = 128)) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(1, device.syncCount)
        assertEquals(1, device.pageProgCount) // failed on the first page
    }

    @Test
    fun emptyArtifactFailsBeforeSync() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader()
        device.open(SerialSettings.DEFAULT)
        val result = Stk500Uploader(0L, 0L)
            .upload(device, FirmwareArtifact("arduino:avr:uno", "empty.bin", ByteArray(0)), UploadOptions()) { }
        assertIs<UploadResult.Failure>(result)
        assertEquals(0, device.syncCount)
    }

    @Test
    fun supportsOnlyAvr() {
        val uploader = Stk500Uploader()
        assertTrue(uploader.supports(firmware))
        assertFalse(uploader.supports(FirmwareArtifact("esp32:esp32:esp32s3", "x", ByteArray(1))))
    }
}
