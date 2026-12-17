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
class EspSerialUploaderTest {

    private val artifact = FirmwareArtifact("esp32:esp32:esp32s3", "app.bin", ByteArray(5000) { (it % 251).toByte() })

    @Test
    fun fullUploadSequenceSucceeds() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice()
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = EspSerialUploader(sleep = {}).upload(device, artifact, UploadOptions(chunkSize = 1024)) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(5000, result.bytesSent)
        assertEquals(1, device.syncCount)
        assertEquals(1, device.spiAttachCount)
        assertEquals(1, device.beginCount)
        assertEquals(0x10000, device.flashOffset)
        assertEquals(5, device.writeCount) // 5 padded 1024B blocks
        assertEquals(1, device.endCount)
        assertEquals(5 * 1024, device.totalBytesWritten)
        assertTrue(device.controlLineHistory.isNotEmpty())
        assertTrue(device.sawReboot)
        assertTrue(device.lastChecksumValid)

        assertIs<UploadEvent.Started>(events.first())
        assertIs<UploadEvent.Succeeded>(events.last())
        assertEquals(listOf(1024, 2048, 3072, 4096, 5000), events.filterIsInstance<UploadEvent.Progress>().map { it.sentBytes })
        assertTrue(events.any { it == UploadEvent.Handshaking })
        assertTrue(events.any { it == UploadEvent.Verifying })
        assertTrue(events.any { it == UploadEvent.Rebooting })
    }

    @Test
    fun flashWriteStatusErrorFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice(failWriteStatus = 1)
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = EspSerialUploader(sleep = {}).upload(device, artifact, UploadOptions(chunkSize = 1024)) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(1, device.beginCount) // reached flash_begin before the failing write
    }

    @Test
    fun unresponsiveBootloaderFails() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice(failSync = true)
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = EspSerialUploader(sleep = {}).upload(device, artifact, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertTrue(events.none { it is UploadEvent.Succeeded })
        assertTrue(device.beginCount == 0) // never got past sync
    }

    @Test
    fun emptyArtifactFailsBeforeSync() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice()
        device.open(SerialSettings.DEFAULT)
        val result = EspSerialUploader(sleep = {})
            .upload(device, FirmwareArtifact("esp32:esp32:esp32s3", "empty.bin", ByteArray(0)), UploadOptions()) { }
        assertIs<UploadResult.Failure>(result)
        assertEquals(0, device.syncCount)
    }

    @Test
    fun supportsOnlyEsp() {
        val uploader = EspSerialUploader()
        assertTrue(uploader.supports(artifact))
        assertFalse(uploader.supports(FirmwareArtifact("arduino:avr:uno", "x", ByteArray(1))))
    }
}
