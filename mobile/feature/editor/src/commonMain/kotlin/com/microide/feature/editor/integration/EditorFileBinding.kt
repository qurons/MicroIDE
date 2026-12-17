package com.microide.feature.editor.integration

import com.microide.feature.editor.api.CodeEditorController
import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.ProjectFileStore

/**
 * Binds a {@link CodeEditorController} (MI-030) to a project file ({@link ProjectFileStore}, MI-022) —
 * MI-031 file→editor wiring. Tracks dirty state (editor text differs from the last saved content), saves
 * through the store (acceptance: text is not lost after save), and honours lifecycle (after {@link #release}
 * updates/saves are ignored, mirroring editor teardown on screen dispose/recreate).
 *
 * The controller is engine-agnostic, so this works for the Sora (Android) and Compose (iOS) engines alike.
 */
class EditorFileBinding(
    private val store: ProjectFileStore,
    private val controller: CodeEditorController,
    private val path: FilePath,
) {
    private var savedContent: String = ""
    private var released = false

    var dirty: Boolean = false
        private set

    /** Loads [content] into the editor as the saved baseline. */
    fun open(content: String) {
        if (released) return
        savedContent = content
        controller.setDocument(EditorDocument(path.pathString, content))
        dirty = false
    }

    /**
     * Shows an unsaved [draft] (kept while the user visited another tab) on top of the saved baseline that
     * [open] loaded, so the tab comes back exactly as it was left and is still marked dirty.
     */
    fun restoreDraft(draft: String) {
        if (released) return
        controller.setDocument(EditorDocument(path.pathString, draft))
        dirty = draft != savedContent
    }

    /** Called when the editor text changes; recomputes the dirty flag. */
    fun onEditorChanged() {
        if (released) return
        dirty = controller.currentText() != savedContent
    }

    /** Saves the current editor text over an existing file; clears dirty only on success. */
    fun save(): FileResult<Unit> = persist(store.write(path, controller.currentText()))

    /** Saves the current editor text as a new file; clears dirty only on success. */
    fun saveAs(): FileResult<Unit> = persist(store.createFile(path, controller.currentText()))

    fun hasUnsavedChanges(): Boolean = dirty

    fun release() {
        released = true
    }

    fun isReleased(): Boolean = released

    private fun persist(result: FileResult<Unit>): FileResult<Unit> {
        if (released) return result
        if (result is FileResult.Ok) {
            savedContent = controller.currentText()
            dirty = false
        }
        return result
    }
}
