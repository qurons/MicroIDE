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

    private val image = ByteArray(300) { (it % 256).toByte() }
    private val firmware = FirmwareArtifact("arduino:avr:uno", "sketch.bin", image)

    @Test
    fun fullUploadPagesVerifiesAndSucceeds() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader()
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader().upload(device, firmware, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(300, result.bytesSent)
        assertEquals(1, device.syncCount)
        assertEquals(3, device.pageWriteCount) // 128 + 128 + 44
        assertEquals(3, device.pageReadCount) // verify pass
        assertEquals(1, device.leaveCount)
        assertEquals(300, device.totalPageBytes)
        assertContentEquals(image, device.flash.copyOfRange(0, 300))

        assertIs<UploadEvent.Started>(events.first())
        assertIs<UploadEvent.Succeeded>(events.last())
        assertEquals(listOf(128, 256, 300), events.filterIsInstance<UploadEvent.Progress>().map { it.sentBytes })
        assertTrue(events.any { it == UploadEvent.Verifying })
        assertTrue(events.any { it == UploadEvent.Rebooting })
    }

    @Test
    fun intelHexArtifactIsDecodedBeforeFlashing() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader()
        val hex = ":100000000C945C000C946E000C946E000C946E00CA\n:00000001FF\n"
        val result = Stk500Uploader().upload(device, FirmwareArtifact("arduino:avr:uno", "blink.hex", hex.encodeToByteArray()), UploadOptions()) { }
        assertIs<UploadResult.Success>(result)
        assertEquals(16, result.bytesSent)
        assertEquals(0x0C, device.flash[0].toInt())
        assertEquals(0x5C, device.flash[2].toInt())
    }

    @Test
    fun syncFailureFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader(failSync = true)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader().upload(device, firmware, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(0, device.pageWriteCount)
    }

    @Test
    fun pageStatusFailureFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader(failPageStatus = 0x11) // STK_FAILED
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader().upload(device, firmware, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(1, device.pageWriteCount) // failed on the first page
    }

    @Test
    fun emptyArtifactFailsBeforeSync() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader()
        val result = Stk500Uploader()
            .upload(device, FirmwareArtifact("arduino:avr:uno", "empty.bin", ByteArray(0)), UploadOptions()) { }
        assertIs<UploadResult.Failure>(result)
        assertEquals(0, device.syncCount)
    }

    @Test
    fun supportsOnlyStk500v1Boards() {
        val uploader = Stk500Uploader()
        assertTrue(uploader.supports(firmware))
        assertFalse(uploader.supports(FirmwareArtifact("arduino:avr:mega", "x", ByteArray(1))))
        assertFalse(uploader.supports(FirmwareArtifact("esp32:esp32:esp32s3", "x", ByteArray(1))))
    }
}
