package com.microide.feature.editor.history

/** One text change: [removed] at [start] was replaced by [inserted]. */
data class TextEdit(val start: Int, val removed: String, val inserted: String) {

    fun applyTo(text: String): String = buildString(text.length - removed.length + inserted.length) {
        append(text, 0, start)
        append(inserted)
        append(text, start + removed.length, text.length)
    }

    fun inverse(): TextEdit = TextEdit(start, inserted, removed)

    /** Caret position after this edit is applied. */
    val caretAfter: Int get() = start + inserted.length

    companion object {
        /** Minimal single edit turning [old] into [new] (common prefix/suffix), or null if equal. */
        fun between(old: String, new: String): TextEdit? {
            if (old == new) return null
            val max = minOf(old.length, new.length)
            var prefix = 0
            while (prefix < max && old[prefix] == new[prefix]) prefix++
            var suffix = 0
            while (suffix < max - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
            return TextEdit(
                start = prefix,
                removed = old.substring(prefix, old.length - suffix),
                inserted = new.substring(prefix, new.length - suffix),
            )
        }
    }
}

/**
 * Diff-based undo/redo stack (EDIT-FR-004) for editors without native history. Stores edits, not
 * snapshots, so memory is proportional to what was typed, not to document size. Consecutive single-word
 * typing is merged into one undo step.
 */
class EditHistory(private val capacity: Int = 500) {

    private val undoStack = ArrayDeque<TextEdit>()
    private val redoStack = ArrayDeque<TextEdit>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(edit: TextEdit) {
        redoStack.clear()
        val last = undoStack.lastOrNull()
        if (last != null && canMerge(last, edit)) {
            undoStack[undoStack.lastIndex] = TextEdit(last.start, last.removed, last.inserted + edit.inserted)
        } else {
            undoStack.addLast(edit)
            if (undoStack.size > capacity) undoStack.removeFirst()
        }
    }

    /** @return text after undo and the caret position, or null if nothing to undo. */
    fun undo(text: String): Pair<String, Int>? {
        val edit = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(edit)
        val inverse = edit.inverse()
        return inverse.applyTo(text) to inverse.caretAfter
    }

    fun redo(text: String): Pair<String, Int>? {
        val edit = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(edit)
        return edit.applyTo(text) to edit.caretAfter
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    private fun canMerge(last: TextEdit, next: TextEdit): Boolean =
        last.removed.isEmpty() && next.removed.isEmpty() &&
            next.start == last.start + last.inserted.length &&
            next.inserted.none { it.isWhitespace() } &&
            last.inserted.none { it.isWhitespace() }
}
