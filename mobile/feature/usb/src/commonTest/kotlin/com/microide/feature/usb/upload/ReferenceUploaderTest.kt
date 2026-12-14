package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.DeviceKind
import com.microide.feature.usb.serial.EchoLoopbackTransport
import com.microide.feature.usb.serial.SerialSettings
import com.microide.feature.usb.serial.SerialTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReferenceUploaderTest {

    private val esp = FirmwareArtifact("esp32:esp32:esp32s3", "firmware.bin", ByteArray(2500))

    @Test
    fun streamsChunksEmitsMonotonicProgressAndSucceeds() = runTest {
        val transport = EchoLoopbackTransport()
        transport.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()

        val result = ReferenceUploader(UploadProtocol.ESP_SERIAL)
            .upload(transport, esp, UploadOptions(chunkSize = 1000)) { events.add(it) }

        assertIs<UploadResult.Success>(result)
        assertEquals(2500, result.bytesSent)
        assertIs<UploadEvent.Started>(events.first())
        assertIs<UploadEvent.Succeeded>(events.last())

        val progress = events.filterIsInstance<UploadEvent.Progress>()
        assertEquals(listOf(1000, 2000, 2500), progress.map { it.sentBytes })
        assertTrue(progress.all { it.fraction > 0f && it.fraction <= 1f })
        assertTrue(events.any { it == UploadEvent.Handshaking })
        assertTrue(events.any { it == UploadEvent.Verifying })
        assertTrue(events.any { it == UploadEvent.Rebooting })
        transport.close()
    }

    @Test
    fun writeFailureMapsToFailedEventAndResult() = runTest {
        val events = mutableListOf<UploadEvent>()
        val result = ReferenceUploader(UploadProtocol.ESP_SERIAL)
            .upload(FailingTransport(), esp, UploadOptions(chunkSize = 512)) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertIs<UploadEvent.Failed>(events.last())
    }

    @Test
    fun emptyArtifactFailsBeforeWriting() = runTest {
        val transport = EchoLoopbackTransport()
        transport.open(SerialSettings.DEFAULT)
        val events = mutableListOf<UploadEvent>()
        val empty = FirmwareArtifact("esp32:esp32:esp32s3", "empty.bin", ByteArray(0))

        val result = ReferenceUploader(UploadProtocol.ESP_SERIAL)
            .upload(transport, empty, UploadOptions()) { events.add(it) }

        assertIs<UploadResult.Failure>(result)
        assertEquals(emptyList<UploadEvent.Progress>(), events.filterIsInstance<UploadEvent.Progress>())
        transport.close()
    }

    @Test
    fun invalidOptionsFailValidation() = runTest {
        val transport = EchoLoopbackTransport()
        transport.open(SerialSettings.DEFAULT)
        val result = ReferenceUploader(UploadProtocol.ESP_SERIAL)
            .upload(transport, esp, UploadOptions(baudRate = 0)) { }
        assertIs<UploadResult.Failure>(result)
        transport.close()
    }

    @Test
    fun supportsOnlyItsOwnProtocol() {
        val uploader = ReferenceUploader(UploadProtocol.ESP_SERIAL)
        assertTrue(uploader.supports(esp))
        assertTrue(!uploader.supports(FirmwareArtifact("arduino:avr:uno", "x", ByteArray(1))))
    }
}

/** SerialTransport whose writes always fail — exercises the error mapping without hardware. */
private class FailingTransport : SerialTransport {
    override val isOpen: Boolean = true
    override val incoming: Flow<ByteArray> = emptyFlow()
    override suspend fun open(settings: SerialSettings): AppResult<Unit> = AppResult.success(Unit)
    override suspend fun write(bytes: ByteArray): AppResult<Unit> =
        AppResult.failure(AppError.Device(DeviceKind.IO, "simulated write failure"))
    override suspend fun close() = Unit
}
