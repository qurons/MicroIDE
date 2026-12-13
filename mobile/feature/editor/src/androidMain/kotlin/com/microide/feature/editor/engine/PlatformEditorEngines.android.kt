package com.microide.feature.editor.engine

import com.microide.feature.editor.compose.ComposeEditorEngine
import com.microide.feature.editor.sora.SoraEditorEngine

actual fun platformEditorEngines(): List<EditorEngine> = listOf(SoraEditorEngine, ComposeEditorEngine)
