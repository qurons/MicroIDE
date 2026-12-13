package com.microide.feature.editor.engine

import com.microide.feature.editor.compose.ComposeEditorEngine

/** Sora Editor is Android-only; iOS falls back to the Compose engine (see ADR-0006). */
actual fun platformEditorEngines(): List<EditorEngine> = listOf(ComposeEditorEngine)
