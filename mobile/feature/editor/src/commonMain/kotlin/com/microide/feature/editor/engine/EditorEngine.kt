package com.microide.feature.editor.engine

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.microide.feature.editor.api.CodeEditorController

/**
 * An editor implementation under evaluation (MI-030). Each engine produces its own [CodeEditorController]
 * and renders it; the lab screen and benchmark drive all engines through the same contract.
 */
interface EditorEngine {
    val id: String
    val displayName: String
    val license: String

    fun createController(): CodeEditorController

    /** Renders [controller], which must have been created by this engine. */
    @Composable
    fun Content(controller: CodeEditorController, modifier: Modifier)
}

/** Engines available on the current platform (Compose everywhere; native engines per platform). */
expect fun platformEditorEngines(): List<EditorEngine>
