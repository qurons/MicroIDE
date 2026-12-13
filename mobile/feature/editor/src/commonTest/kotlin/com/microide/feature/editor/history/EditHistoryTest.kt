package com.microide.feature.editor.history

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditHistoryTest {

    @Test
    fun betweenFindsMinimalEdit() {
        assertEquals(TextEdit(3, "", "X"), TextEdit.between("abcdef", "abcXdef"))
        assertEquals(TextEdit(1, "bc", ""), TextEdit.between("abcd", "ad"))
        assertEquals(TextEdit(1, "b", "Z"), TextEdit.between("abc", "aZc"))
        assertEquals(TextEdit(2, "", "a"), TextEdit.between("aa", "aaa"))
        assertNull(TextEdit.between("same", "same"))
    }

    @Test
    fun applyAndInverseRoundTrip() {
        val edit = TextEdit(2, "cd", "XYZ")
        val after = edit.applyTo("abcdef")
        assertEquals("abXYZef", after)
        assertEquals("abcdef", edit.inverse().applyTo(after))
        assertEquals(5, edit.caretAfter)
    }

    @Test
    fun undoRedoRestoresTextAndCaret() {
        val history = EditHistory()
        var text = "int a;"
        val edit = TextEdit(5, "", " = 1")
        history.record(edit)
        text = edit.applyTo(text)

        val (undone, caret) = history.undo(text)!!
        assertEquals("int a;", undone)
        assertEquals(5, caret)
        assertTrue(history.canRedo)

        val (redone, redoCaret) = history.redo(undone)!!
        assertEquals("int a = 1;", redone)
        assertEquals(9, redoCaret)
    }

    @Test
    fun consecutiveTypingOfOneWordIsOneUndoStep() {
        val history = EditHistory()
        var text = ""
        "setup".forEachIndexed { i, c ->
            val e = TextEdit(i, "", c.toString())
            history.record(e)
            text = e.applyTo(text)
        }
        assertEquals("", history.undo(text)!!.first)
        assertFalse(history.canUndo)
    }

    @Test
    fun whitespaceBreaksUndoGroups() {
        val history = EditHistory()
        var text = ""
        "a b".forEachIndexed { i, c ->
            val e = TextEdit(i, "", c.toString())
            history.record(e)
            text = e.applyTo(text)
        }
        text = history.undo(text)!!.first
        assertEquals("a ", text)
    }

    @Test
    fun newEditClearsRedoAndCapacityIsBounded() {
        val history = EditHistory(capacity = 3)
        var text = "0"
        repeat(5) { i ->
            val e = TextEdit(0, "", " $i") // whitespace ⇒ never merged
            history.record(e)
            text = e.applyTo(text)
        }
        var undos = 0
        while (history.undo(text)?.also { text = it.first } != null) undos++
        assertEquals(3, undos)

        history.record(TextEdit(0, "", "x"))
        assertFalse(history.canRedo)
        assertNull(EditHistory().undo("x"))
    }
}
