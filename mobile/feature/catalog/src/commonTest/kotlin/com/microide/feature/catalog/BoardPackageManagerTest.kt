package com.microide.feature.catalog

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BoardPackageManagerTest {

    @Test
    fun `sha256 matches FIPS 180-4 test vectors`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hex(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc".encodeToByteArray()),
        )
    }

    @Test
    fun `install reports progress, verifies sha256, and pins package version`() = runTest {
        val payload = "esp32-core-metadata-v3.0.7".encodeToByteArray()
        val expectedSha = Sha256.hex(payload)
        val observedProgress = mutableListOf<Int>()

        val manager = BoardPackageManager { _, onProgress ->
            onProgress(25)
            observedProgress += 25
            onProgress(75)
            observedProgress += 75
            onProgress(100)
            observedProgress += 100
            payload
        }

        val spec = BoardPackageSpec(
            id = "esp32:esp32",
            version = "3.0.7",
            url = "https://packages.microide.dev/esp32-3.0.7.tar.gz",
            sha256 = expectedSha,
            sizeBytes = payload.size.toLong(),
        )

        val result = manager.install(spec)
        val installed = assertIs<PackageInstallState.Installed>(result)
        assertEquals("3.0.7", installed.pinnedVersion)
        assertEquals(expectedSha, installed.sha256)
        assertEquals(listOf(25, 75, 100), observedProgress)
        assertEquals(mapOf("esp32:esp32" to "3.0.7"), manager.pinnedPackages())

        manager.uninstall("esp32:esp32")
        assertEquals(PackageInstallState.NotInstalled, manager.stateOf("esp32:esp32"))
        assertTrue(manager.pinnedPackages().isEmpty())
    }

    @Test
    fun `install rejects tampered payload with checksum mismatch`() = runTest {
        val goodPayload = "arduino-avr-1.8.6".encodeToByteArray()
        val tamperedPayload = "arduino-avr-1.8.6-TAMPERED".encodeToByteArray()
        val manager = BoardPackageManager { _, onProgress ->
            onProgress(100)
            tamperedPayload
        }

        val spec = BoardPackageSpec(
            id = "arduino:avr",
            version = "1.8.6",
            url = "https://packages.microide.dev/avr-1.8.6.tar.gz",
            sha256 = Sha256.hex(goodPayload),
            sizeBytes = goodPayload.size.toLong(),
        )

        val result = manager.install(spec)
        val failed = assertIs<PackageInstallState.Failed>(result)
        assertTrue(failed.reason.contains("SHA-256 mismatch"))
        assertTrue(manager.pinnedPackages().isEmpty())
    }

    @Test
    fun `spec rejects insecure http URLs`() {
        assertFailsWith<IllegalArgumentException> {
            BoardPackageSpec(
                id = "arduino:avr",
                version = "1.8.6",
                url = "http://insecure.example.com/pkg.tar.gz",
                sha256 = "0".repeat(64),
                sizeBytes = 10,
            )
        }
    }
}
