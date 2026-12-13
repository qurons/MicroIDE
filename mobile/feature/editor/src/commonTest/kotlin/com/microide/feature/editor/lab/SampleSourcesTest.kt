package com.microide.feature.editor.lab

import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.editor.api.EditorLanguage
import com.microide.feature.editor.api.EditorRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SampleSourcesTest {

    @Test
    fun generatesExactLineCountDeterministically() {
        listOf(1, 7, 1_000, 10_000).forEach { n ->
            val text = SampleSources.generate(n)
            assertEquals(n, text.count { it == '\n' } + 1)
            assertEquals(text, SampleSources.generate(n))
        }
        assertTrue(SampleSources.generate(100).contains("digitalWrite"))
        assertFailsWith<IllegalArgumentException> { SampleSources.generate(0) }
    }

    @Test
    fun languageIsDetectedFromExtension() {
        assertEquals(EditorLanguage.CPP, EditorDocument("src/main.ino", "").language)
        assertEquals(EditorLanguage.CPP, EditorDocument("lib/x.HPP", "").language)
        assertEquals(EditorLanguage.PLAIN, EditorDocument("README.md", "").language)
        assertEquals(EditorLanguage.PLAIN, EditorDocument("Makefile", "").language)
    }

    @Test
    fun rangeValidation() {
        assertEquals(3, EditorRange(2, 5).length)
        assertTrue(EditorRange(4, 4).isCollapsed)
        assertFailsWith<IllegalArgumentException> { EditorRange(5, 2) }
        assertFailsWith<IllegalArgumentException> { EditorRange(-1, 2) }
    }
}
