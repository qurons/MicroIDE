package com.microide.feature.files

import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Verifies iOS NSFileManager-backed [IosDiskProjectFileStore] persists, renames, lists, and deletes atomically. */
class IosDiskProjectFileStoreTest {

    @Test
    fun atomicWriteRenameAndReopenPersistOnDisk() {
        val root = "${NSTemporaryDirectory()}microide-ios-test-${NSUUID().UUIDString}"
        try {
            val store1 = IosDiskProjectFileStore(root)
            assertIs<FileResult.Ok<Unit>>(store1.createFile(FilePath.of("src/main.ino"), "void setup(){}"))
            assertIs<FileResult.Ok<Unit>>(store1.write(FilePath.of("src/main.ino"), "void setup(){ Serial.begin(115200); }"))
            assertIs<FileResult.Ok<Unit>>(store1.createFile(FilePath.of("src/pins.h"), "#pragma once"))

            // Rename collision rejected
            val collision = store1.rename(FilePath.of("src/main.ino"), "pins.h")
            assertIs<FileResult.Err>(collision)
            assertEquals(FileError.ALREADY_EXISTS, collision.error)

            // Valid rename
            val renamed = assertIs<FileResult.Ok<FilePath>>(store1.rename(FilePath.of("src/pins.h"), "board_pins.h"))
            assertEquals("src/board_pins.h", renamed.value.pathString)

            // Reopen store on the same directory (simulates app restart)
            val store2 = IosDiskProjectFileStore(root)
            val content = assertIs<FileResult.Ok<String>>(store2.read(FilePath.of("src/main.ino")))
            assertEquals("void setup(){ Serial.begin(115200); }", content.value)
            val tree = assertIs<FileResult.Ok<List<FileNode>>>(store2.tree())
            assertEquals(1, tree.value.size)
            assertEquals("src", tree.value.first().name)
            assertEquals(2, tree.value.first().children.size)

            assertIs<FileResult.Ok<Unit>>(store2.delete(FilePath.of("src/board_pins.h")))
            assertIs<FileResult.Err>(store2.read(FilePath.of("src/board_pins.h")))
        } finally {
            @OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
            NSFileManager.defaultManager.removeItemAtPath(root, error = null)
        }
    }
}
