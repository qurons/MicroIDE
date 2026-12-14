package com.microide.feature.usb.upload

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class UploaderRegistryTest {

    private fun artifact(fqbn: String) = FirmwareArtifact(fqbn, "fw.bin", byteArrayOf(1, 2, 3))

    @Test
    fun resolvesRegisteredProtocol() {
        val registry = UploaderRegistry(listOf(ReferenceUploader(UploadProtocol.ESP_SERIAL)))
        val resolution = registry.resolve(artifact("esp32:esp32:esp32s3"))
        assertIs<UploaderRegistry.Resolution.Supported>(resolution)
        assertEquals(UploadProtocol.ESP_SERIAL, resolution.uploader.protocol)
        assertEquals(null, registry.errorFor(resolution))
    }

    @Test
    fun unknownBoardIsUnsupportedProtocol() {
        val registry = UploaderRegistry(listOf(ReferenceUploader(UploadProtocol.ESP_SERIAL)))
        val resolution = registry.resolve(artifact("riscv:foo:bar"))
        assertIs<UploaderRegistry.Resolution.UnsupportedProtocol>(resolution)
        assertNotNull(registry.errorFor(resolution))
    }

    @Test
    fun knownProtocolWithoutUploaderReportsNoUploader() {
        // Only ESP registered; an Arduino Uno maps to AVR_STK500 which has no uploader yet.
        val registry = UploaderRegistry(listOf(ReferenceUploader(UploadProtocol.ESP_SERIAL)))
        val resolution = registry.resolve(artifact("arduino:avr:uno"))
        assertIs<UploaderRegistry.Resolution.NoUploaderForProtocol>(resolution)
        assertEquals(UploadProtocol.AVR_STK500, resolution.protocol)
    }
}
