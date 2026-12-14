package com.microide.feature.files

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** MI-021 / SPEC-PROJ-001 (PROJ-FR-004, PROJ-FR-006, PROJ-FR-012): real disk atomic persistence tests. */
class AtomicDiskProjectFileStoreTest {

    @Test
    fun atomicWritePersistsAcrossStoreReopenAndBlocksRenameCollision() {
        val dir = Files.createTempDirectory("microide-disk-store").toFile()
        try {
            val store = AtomicDiskProjectFileStore(dir)
            val mainPath = FilePath.of("src/main.ino")
            assertIs<FileResult.Ok<Unit>>(store.createFile(mainPath, "void setup(){}"))
            assertIs<FileResult.Ok<Unit>>(store.write(mainPath, "void setup(){ Serial.begin(115200); }"))

            // Reopen a fresh store over the same directory (simulates app restart)
            val reopened = AtomicDiskProjectFileStore(dir)
            val read = assertIs<FileResult.Ok<String>>(reopened.read(mainPath))
            assertEquals("void setup(){ Serial.begin(115200); }", read.value)

            // Rename collision rejected (PROJ-FR-012)
            val other = FilePath.of("src/helper.h")
            assertIs<FileResult.Ok<Unit>>(reopened.createFile(other, "#pragma once"))
            val collision = assertIs<FileResult.Err>(reopened.rename(mainPath, "helper.h"))
            assertEquals(FileError.ALREADY_EXISTS, collision.error)

            // Tree + delete work cleanly
            val tree = assertIs<FileResult.Ok<List<FileNode>>>(reopened.tree()).value
            assertEquals(1, tree.size)
            assertEquals("src", tree[0].name)
            assertEquals(2, tree[0].children.size)

            assertIs<FileResult.Ok<Unit>>(reopened.delete(FilePath.of("src")))
            assertEquals(emptyList(), assertIs<FileResult.Ok<List<FileNode>>>(reopened.tree()).value)
        } finally {
            dir.deleteRecursively()
        }
    }
}
