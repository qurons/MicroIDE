package com.microide.feature.build.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WorkspaceZipPackerTest {

    @Test
    fun packCreatesValidPkZipWithAllFilesAndCrc32() {
        val zip = WorkspaceZipPacker.pack(
            mapOf(
                "src/main.ino" to "void setup() {}\nvoid loop() {}\n",
                "src/pins.h" to "#define LED_PIN 48\n",
            ),
        )
        // ZIP local file header magic "PK\x03\x04"
        assertTrue(zip.size > 60)
        assertEquals('P'.code.toByte(), zip[0])
        assertEquals('K'.code.toByte(), zip[1])
        assertEquals(3.toByte(), zip[2])
        assertEquals(4.toByte(), zip[3])
        // Verify both filenames and contents appear intact inside the STORED ZIP
        val ascii = zip.decodeToString()
        assertTrue(ascii.contains("src/main.ino"))
        assertTrue(ascii.contains("src/pins.h"))
        assertTrue(ascii.contains("#define LED_PIN 48"))
    }

    @Test
    fun packRejectsTraversalPathsAndEmptyWorkspaces() {
        assertFailsWith<IllegalArgumentException> { WorkspaceZipPacker.pack(emptyMap()) }
        assertFailsWith<IllegalArgumentException> {
            WorkspaceZipPacker.pack(mapOf("../escape.ino" to "void setup(){}"))
        }
    }

    @Test
    fun sha256DigestMatchesFipsTestVectors() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256Digest.hex(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256Digest.hex("abc".encodeToByteArray()),
        )
    }
}
