package com.microide.feature.usb.upload

import com.microide.feature.usb.serial.SerialSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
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

        val result = Stk500Uploader().upload(device, firmware, UploadOptions(chunkSize = 128)) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(300, result.bytesSent)
        assertEquals(1, device.syncCount)
        assertEquals(3, device.loadAddressCount) // 128 + 128 + 44
        assertEquals(3, device.pageLoadCount)
        assertEquals(3, device.pageEraseCount)
        assertEquals(3, device.pageWriteCount)
        assertEquals(1, device.leaveBootCount)
        assertEquals(300, device.totalPageBytes)
        assertTrue(device.lastCrcValid)

        assertIs<UploadEvent.Started>(events.first())
        assertIs<UploadEvent.Succeeded>(events.last())
        assertEquals(listOf(128, 256, 300), events.filterIsInstance<UploadEvent.Progress>().map { it.sentBytes })
        assertTrue(events.any { it == UploadEvent.Handshaking })
        assertTrue(events.any { it == UploadEvent.Rebooting })
    }

    @Test
    fun syncFailureFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader(failSync = true)
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader().upload(device, firmware, UploadOptions(chunkSize = 128)) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(0, device.pageLoadCount)
    }

    @Test
    fun pageStatusFailureFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader(failPageStatus = 0x11) // STK_FAILED
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = Stk500Uploader().upload(device, firmware, UploadOptions(chunkSize = 128)) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(1, device.syncCount)
        assertEquals(1, device.pageLoadCount) // failed on the first page
    }

    @Test
    fun emptyArtifactFailsBeforeSync() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeArduinoBootloader()
        device.open(SerialSettings.DEFAULT)
        val result = Stk500Uploader()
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
