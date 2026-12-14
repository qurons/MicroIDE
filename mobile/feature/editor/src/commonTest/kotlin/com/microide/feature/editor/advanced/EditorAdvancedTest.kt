package com.microide.feature.editor.advanced

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorAdvancedTest {

    @Test
    fun keywordCompletion() = runTest {
        val provider = KeywordCompletionProvider()
        assertTrue(provider.complete(CompletionContext("di", 2)).any { it.label == "digitalWrite" })
        assertTrue(provider.complete(CompletionContext("digitalWrite", 12)).any { it.label == "digitalWrite" })
        assertTrue(provider.complete(CompletionContext("", 0)).isEmpty())
    }

    @Test
    fun symbolAndCompositeCompletion() = runTest {
        val symbols = SymbolCompletionProvider { listOf("myPin", "mode") }
        assertTrue(symbols.complete(CompletionContext("my", 2)).any { it.label == "myPin" })

        val composite = CompositeCompletionProvider(listOf(KeywordCompletionProvider(), symbols))
        val items = composite.complete(CompletionContext("my", 2))
        assertEquals(items.size, items.distinctBy { it.label }.size)
    }

    @Test
    fun snippetExpandSubstitutesAndDefaults() {
        val forSnippet = SnippetLibrary.byName("for")!!
        assertEquals(
            "for (int k = 0; k < 10; k++) {\n\t\n}",
            forSnippet.expand(mapOf("1" to "k", "2" to "10")),
        )
        val ifSnippet = SnippetLibrary.byName("if")!!
        assertEquals("if (condition) {\n\t\n}", ifSnippet.expand()) // ${1:condition} -> inline default
        assertNotNull(SnippetLibrary.byName("loop"))
        assertNull(SnippetLibrary.byName("nope"))
        assertTrue(SnippetLibrary.matching("s").any { it.name == "setup" })
    }

    @Test
    fun codeFoldingRegions() {
        val regions = CodeFolding.foldRegions("void f() {\n  int x;\n}")
        assertEquals(listOf(FoldRegion(0, 2, FoldKind.BRACE)), regions)
        assertEquals(emptyList<FoldRegion>(), CodeFolding.foldRegions("{}")) // single-line not collapsible
        val nested = CodeFolding.foldRegions("{\n{\n}\n}")
        assertTrue(nested.contains(FoldRegion(1, 2, FoldKind.BRACE)))
        assertTrue(nested.contains(FoldRegion(0, 3, FoldKind.BRACE)))
    }

    @Test
    fun symbolIndexFindsFunctionsAndVariables() {
        val symbols = SymbolIndex.from("void setup() {\n  int led = 13;\n}\nvoid loop() {}")
        val names = symbols.map { it.name }
        assertTrue("setup" in names, names.toString())
        assertTrue("loop" in names, names.toString())
        assertTrue(symbols.any { it.name == "led" && it.kind == SymbolKind.VARIABLE })
    }

    @Test
    fun analyzerDetectsUnbalancedBraces() {
        assertTrue(IncrementalAnalyzer().analyze("void f() {\n}").isEmpty())
        assertTrue(IncrementalAnalyzer().analyze("{\n").any { it.message.contains("Unclosed") })
        assertTrue(IncrementalAnalyzer().analyze("}").any { it.message.contains("Unmatched") })
    }

    @Test
    fun incrementalUpdateMatchesFullAnalyze() {
        val base = "void f() {\n  int x;\n}"
        val analyzer = IncrementalAnalyzer()
        analyzer.analyze(base)
        val incremental = analyzer.updateLine(1, "  int y; {")

        val fresh = IncrementalAnalyzer().analyze("void f() {\n  int y; {\n}")
        assertEquals(fresh.map { it.message }.sorted(), incremental.map { it.message }.sorted())
    }
}
