package com.microide.feature.editor.integration

import com.microide.feature.editor.api.CodeEditorController
import com.microide.feature.editor.api.EditorDiagnostic
import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.editor.api.EditorRange
import com.microide.feature.editor.api.EditorTheme
import com.microide.feature.files.FileError
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.InMemoryProjectFileStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EditorFileBindingTest {

    private class FakeEditorController : CodeEditorController {
        var text = ""
        override val lineCount: Int get() = text.split("\n").size
        override fun setDocument(document: EditorDocument) { text = document.text }
        override fun currentText(): String = text
        override fun replaceText(range: EditorRange, replacement: String) {
            text = text.substring(0, range.start) + replacement + text.substring(range.end)
        }
        override fun setDiagnostics(items: List<EditorDiagnostic>) = Unit
        override fun setTheme(theme: EditorTheme) = Unit
        override fun currentSelection(): EditorRange? = null
        override fun undo(): Boolean = false
        override fun redo(): Boolean = false
        override fun scrollToLine(line: Int) = Unit
    }

    private val path = FilePath.of("src/main.ino")

    @Test
    fun openLoadsContentAndIsNotDirty() {
        val store = InMemoryProjectFileStore()
        store.createFile(path, "void setup(){}")
        val controller = FakeEditorController()
        val binding = EditorFileBinding(store, controller, path)

        binding.open("void setup(){}")
        assertFalse(binding.dirty)
        assertEquals("void setup(){}", controller.text)
    }

    @Test
    fun editMarksDirtyAndSameTextDoesNot() {
        val store = InMemoryProjectFileStore()
        store.createFile(path, "a")
        val controller = FakeEditorController()
        val binding = EditorFileBinding(store, controller, path)
        binding.open("a")

        controller.text = "ab"
        binding.onEditorChanged()
        assertTrue(binding.hasUnsavedChanges())

        controller.text = "a"
        binding.onEditorChanged()
        assertFalse(binding.hasUnsavedChanges())
    }

    @Test
    fun savePersistsAndClearsDirty() {
        val store = InMemoryProjectFileStore()
        store.createFile(path, "original")
        val controller = FakeEditorController()
        val binding = EditorFileBinding(store, controller, path)
        binding.open("original")

        controller.text = "edited"
        binding.onEditorChanged()

        assertIs<FileResult.Ok<Unit>>(binding.save())
        assertFalse(binding.hasUnsavedChanges())
        // text is not lost after save (acceptance)
        assertEquals("edited", (store.read(path) as FileResult.Ok).value)
    }

    @Test
    fun saveMissingFileKeepsDirtyAndReportsError() {
        val store = InMemoryProjectFileStore() // path not created
        val controller = FakeEditorController()
        val binding = EditorFileBinding(store, controller, path)
        binding.open("content")
        controller.text = "content edited"
        binding.onEditorChanged()

        val result = binding.save()
        assertIs<FileResult.Err>(result)
        assertEquals(FileError.NOT_FOUND, result.error)
        assertTrue(binding.hasUnsavedChanges())
    }

    @Test
    fun saveAsCreatesNewFile() {
        val store = InMemoryProjectFileStore()
        val controller = FakeEditorController()
        val binding = EditorFileBinding(store, controller, path)
        binding.open("brand new")

        assertIs<FileResult.Ok<Unit>>(binding.saveAs())
        assertFalse(binding.hasUnsavedChanges())
        assertEquals("brand new", (store.read(path) as FileResult.Ok).value)
    }

    @Test
    fun releaseIgnoresLaterUpdates() {
        val store = InMemoryProjectFileStore()
        store.createFile(path, "x")
        val controller = FakeEditorController()
        val binding = EditorFileBinding(store, controller, path)
        binding.open("x")
        binding.release()

        controller.text = "changed after release"
        binding.onEditorChanged()
        assertFalse(binding.hasUnsavedChanges()) // lifecycle: ignored after release
        assertTrue(binding.isReleased())
    }
}
