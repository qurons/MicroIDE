package com.microide.feature.files

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FilePathTest {

    @Test
    fun parsesAndNavigatesValidPath() {
        val path = FilePath.of("src/main.ino")
        assertEquals("src/main.ino", path.pathString)
        assertEquals(listOf("src", "main.ino"), path.segments)
        assertEquals("main.ino", path.name())
        assertEquals("src", path.parent()?.pathString)
    }

    @Test
    fun topHasNoParent() {
        assertNull(FilePath.of("main.ino").parent())
    }

    @Test
    fun blocksTraversal() {
        assertEquals(FileError.TRAVERSAL, assertFailsWith<FileOperationException> { FilePath.of("../etc/passwd") }.error)
        assertEquals(FileError.TRAVERSAL, assertFailsWith<FileOperationException> { FilePath.of("a/../../b") }.error)
        assertEquals(FileError.TRAVERSAL, assertFailsWith<FileOperationException> { FilePath.of("/abs/path") }.error)
    }

    @Test
    fun rejectsIllegalCharacters() {
        assertEquals(FileError.INVALID_PATH, assertFailsWith<FileOperationException> { FilePath.of("bad name") }.error)
        assertEquals(FileError.INVALID_PATH, assertFailsWith<FileOperationException> { FilePath.of("a;b") }.error)
        assertEquals(FileError.INVALID_PATH, assertFailsWith<FileOperationException> { FilePath.of("a\\b") }.error)
    }

    @Test
    fun rejectsEmptyAndDotSegments() {
        assertEquals(FileError.INVALID_PATH, assertFailsWith<FileOperationException> { FilePath.of("") }.error)
        assertEquals(FileError.INVALID_PATH, assertFailsWith<FileOperationException> { FilePath.of("a//b") }.error)
        assertEquals(FileError.INVALID_PATH, assertFailsWith<FileOperationException> { FilePath.of("a/./b") }.error)
    }
}
