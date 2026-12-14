package com.microide.feature.editor.advanced

import com.microide.feature.editor.highlight.CppLexer
import com.microide.feature.editor.highlight.LexState

enum class FoldKind { BRACE }

/** A foldable region spanning [startLine]..[endLine] (0-based, inclusive). */
data class FoldRegion(val startLine: Int, val endLine: Int, val kind: FoldKind) {
    val collapsible: Boolean get() = endLine > startLine
}

/**
 * Brace-based code folding (MI-033): pairs `{`/`}` (ignoring those inside comments/strings via {@link CppLexer})
 * and yields multi-line regions. Pure and unit-tested; the editor renders fold gutters from these.
 */
object CodeFolding {

    fun foldRegions(text: String): List<FoldRegion> {
        val stack = ArrayList<Int>()
        val regions = ArrayList<FoldRegion>()
        var state = LexState.DEFAULT
        text.split("\n").forEachIndexed { index, line ->
            val lineTokens = CppLexer.tokenizeLine(line, state)
            state = lineTokens.endState
            for (token in lineTokens.tokens) {
                when (line.substring(token.start, token.end)) {
                    "{" -> stack.add(index)
                    "}" -> {
                        val open = stack.removeLastOrNull()
                        if (open != null && open < index) regions.add(FoldRegion(open, index, FoldKind.BRACE))
                    }
                }
            }
        }
        return regions.sortedWith(compareBy({ it.startLine }, { it.endLine }))
    }
}
