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
class EspSerialUploaderTest {

    private val artifact = FirmwareArtifact("esp32:esp32:esp32s3", "app.bin", ByteArray(5000) { (it % 251).toByte() })

    /** Tiny non-cryptographic stand-in for MD5 — the protocol only needs host and device to agree. */
    private val fakeMd5: (ByteArray) -> ByteArray = { data ->
        ByteArray(16) { i -> data.foldIndexed(i) { idx, acc, b -> acc * 31 + b + idx }.toByte() }
    }

    @Test
    fun fullUploadSequenceSucceeds() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice()
        device.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = EspSerialUploader().upload(device, artifact, UploadOptions(flashAddress = 0x10000)) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(5000, result.bytesSent)
        assertEquals(1, device.syncCount)
        assertEquals(1, device.attachCount)
        assertEquals(5, device.writeCount) // 4 full 1 KiB blocks + 1 padded block
        assertTrue(device.allChecksumsValid)
        assertEquals(20, device.lastBeginLength) // ESP32-S3 ROM takes the extra "encrypted" word
        assertContentEquals(artifact.bytes, device.read(0x10000, 5000))

        assertIs<UploadEvent.Started>(events.first())
        assertIs<UploadEvent.Succeeded>(events.last())
        assertEquals(listOf(1024, 2048, 3072, 4096, 5000), events.filterIsInstance<UploadEvent.Progress>().map { it.sentBytes })
        assertTrue(events.any { it == UploadEvent.Handshaking })
        assertTrue(events.any { it == UploadEvent.Rebooting })
    }

    @Test
    fun multiRegionUploadWritesEveryImageAtItsOffsetAndVerifiesMd5() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice(md5 = fakeMd5)
        val boot = ByteArray(3000) { 1 }
        val parts = ByteArray(3072) { 2 }
        val app = ByteArray(9000) { (it * 7).toByte() }
        val multi = FirmwareArtifact(
            "esp32:esp32:esp32", "firmware", ByteArray(0),
            regions = listOf(FlashRegion(0x1000, "bootloader", boot), FlashRegion(0x8000, "partitions", parts), FlashRegion(0x10000, "app", app)),
        )
        val events = mutableListOf<UploadEvent>()
        val result = EspSerialUploader(md5 = fakeMd5).upload(device, multi, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(boot.size + parts.size + app.size, result.bytesSent)
        assertEquals(16, device.lastBeginLength) // classic ESP32 ROM: 4 words
        assertContentEquals(boot, device.read(0x1000, boot.size))
        assertContentEquals(parts, device.read(0x8000, parts.size))
        assertContentEquals(app, device.read(0x10000, app.size))
        assertEquals(3, events.count { it == UploadEvent.Verifying })
    }

    @Test
    fun flashWriteStatusErrorFailsUpload() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice(failWriteStatus = 0x05)
        val events = mutableListOf<UploadEvent>()

        val result = EspSerialUploader().upload(device, artifact, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertEquals(1, device.beginCount)
    }

    @Test
    fun unresponsiveBootloaderFails() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice(failSync = true)
        val events = mutableListOf<UploadEvent>()

        val result = EspSerialUploader().upload(device, artifact, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
        assertTrue(events.none { it is UploadEvent.Succeeded })
        assertEquals(0, device.beginCount)
    }

    @Test
    fun emptyArtifactFailsBeforeSync() = runTest(UnconfinedTestDispatcher()) {
        val device = FakeEspDevice()
        val result = EspSerialUploader()
            .upload(device, FirmwareArtifact("esp32:esp32:esp32s3", "empty.bin", ByteArray(0)), UploadOptions()) { }
        assertIs<UploadResult.Failure>(result)
        assertEquals(0, device.syncCount)
    }

    @Test
    fun esp8266EraseSizeMatchesEsptool() {
        assertEquals(4096, EspSerialUploader.esp8266EraseSize(0, 4096))
        assertEquals(0x8000, EspSerialUploader.esp8266EraseSize(0, 0x10000)) // ROM erases twice what it is asked
    }

    @Test
    fun supportsOnlyEsp() {
        val uploader = EspSerialUploader()
        assertTrue(uploader.supports(artifact))
        assertFalse(uploader.supports(FirmwareArtifact("arduino:avr:uno", "x", ByteArray(1))))
    }
}
