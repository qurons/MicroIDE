package com.microide.feature.files

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class InMemoryProjectFileStoreTest {

    private fun ok(result: FileResult<*>) {
        if (result is FileResult.Err) error("expected Ok but got ${result.error}")
    }

    @Test
    fun createFileAutoCreatesParentsAndReadsBack() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("src/main.ino"), "void setup(){}"))
        val read = store.read(FilePath.of("src/main.ino"))
        assertIs<FileResult.Ok<String>>(read)
        assertEquals("void setup(){}", read.value)
        // src auto-created as a directory visible at root
        val root = store.list(null)
        assertIs<FileResult.Ok<List<FileNode>>>(root)
        assertTrue(root.value.any { it.name == "src" && it.isDirectory })
    }

    @Test
    fun duplicateCreateAndMissingRead() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("a.ino"), "x"))
        assertEquals(FileError.ALREADY_EXISTS, (store.createFile(FilePath.of("a.ino"), "y") as FileResult.Err).error)
        assertEquals(FileError.NOT_FOUND, (store.read(FilePath.of("missing.ino")) as FileResult.Err).error)
    }

    @Test
    fun writeUpdatesExisting() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("a.ino"), "one"))
        ok(store.write(FilePath.of("a.ino"), "two"))
        assertEquals("two", (store.read(FilePath.of("a.ino")) as FileResult.Ok).value)
    }

    @Test
    fun nestedFolderTree() {
        val store = InMemoryProjectFileStore()
        ok(store.mkdir(FilePath.of("lib/utils")))
        ok(store.createFile(FilePath.of("lib/utils/helper.h"), "#pragma once"))
        val tree = store.tree()
        assertIs<FileResult.Ok<List<FileNode>>>(tree)
        val lib = tree.value.first { it.name == "lib" }
        val utils = lib.children.first { it.name == "utils" }
        assertEquals("helper.h", utils.children.first().name)
    }

    @Test
    fun renameFileAndMoveDirectorySubtree() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("old.ino"), "x"))
        val renamed = store.rename(FilePath.of("old.ino"), "new.ino")
        assertIs<FileResult.Ok<FilePath>>(renamed)
        assertEquals("new.ino", renamed.value.pathString)
        assertEquals(FileError.NOT_FOUND, (store.read(FilePath.of("old.ino")) as FileResult.Err).error)

        ok(store.mkdir(FilePath.of("pkg")))
        ok(store.createFile(FilePath.of("pkg/a.ino"), "content"))
        ok(store.rename(FilePath.of("pkg"), "lib"))
        assertEquals("content", (store.read(FilePath.of("lib/a.ino")) as FileResult.Ok).value) // subtree moved
    }

    @Test
    fun deleteRemovesSubtree() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("dir/f1.ino"), "1"))
        ok(store.createFile(FilePath.of("dir/f2.ino"), "2"))
        ok(store.delete(FilePath.of("dir")))
        assertEquals(FileError.NOT_FOUND, (store.read(FilePath.of("dir/f1.ino")) as FileResult.Err).error)
    }

    @Test
    fun listOnFileIsNotADirectory() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("a.ino"), "x"))
        assertEquals(FileError.NOT_A_DIRECTORY, (store.list(FilePath.of("a.ino")) as FileResult.Err).error)
    }

    @Test
    fun renameCollisionRejected() {
        val store = InMemoryProjectFileStore()
        ok(store.createFile(FilePath.of("a.ino"), "1"))
        ok(store.createFile(FilePath.of("b.ino"), "2"))
        assertEquals(FileError.ALREADY_EXISTS, (store.rename(FilePath.of("a.ino"), "b.ino") as FileResult.Err).error)
    }
}
