package com.microide.feature.editor.integration

import com.microide.feature.files.FilePath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Workspace-scoped editor state shared across bottom-bar tab switches (Code ↔ Build ↔ Serial).
 * Preserves the last active file tab and unsaved per-file buffers even when the user switches
 * away from the Code screen and returns later.
 */
class EditorSessionState(
    initialPath: FilePath = FilePath.of("src/main.ino"),
) {
    private val _activePath = MutableStateFlow(initialPath)
    val activePath: StateFlow<FilePath> = _activePath.asStateFlow()

    private val _unsavedBuffers = MutableStateFlow<Map<String, String>>(emptyMap())
    val unsavedBuffers: StateFlow<Map<String, String>> = _unsavedBuffers.asStateFlow()

    fun setActivePath(path: FilePath) {
        _activePath.value = path
    }

    fun getBuffer(path: FilePath): String? = _unsavedBuffers.value[path.pathString]

    fun putBuffer(path: FilePath, content: String) {
        _unsavedBuffers.update { it + (path.pathString to content) }
    }

    fun clearBuffer(path: FilePath) {
        _unsavedBuffers.update { it - path.pathString }
    }

    fun clearAllBuffers() {
        _unsavedBuffers.value = emptyMap()
    }

    fun snapshotBuffers(): Map<String, String> = _unsavedBuffers.value
}
