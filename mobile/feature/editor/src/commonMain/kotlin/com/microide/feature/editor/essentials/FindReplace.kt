package com.microide.feature.editor.essentials

/** A found match as a half-open `[start, end)` char range (MI-032 find/replace). */
data class Match(val start: Int, val end: Int)

object FindReplace {

    fun findAll(text: String, query: String, caseSensitive: Boolean = true): List<Match> {
        if (query.isEmpty()) return emptyList()
        val haystack = if (caseSensitive) text else text.lowercase()
        val needle = if (caseSensitive) query else query.lowercase()
        val matches = mutableListOf<Match>()
        var index = haystack.indexOf(needle)
        while (index >= 0) {
            matches.add(Match(index, index + needle.length))
            index = haystack.indexOf(needle, index + needle.length)
        }
        return matches
    }

    /** Replaces every match; returns the new text and the number of replacements. */
    fun replaceAll(text: String, query: String, replacement: String, caseSensitive: Boolean = true): Pair<String, Int> {
        val matches = findAll(text, query, caseSensitive)
        if (matches.isEmpty()) return text to 0
        val sb = StringBuilder()
        var last = 0
        for (m in matches) {
            sb.append(text, last, m.start)
            sb.append(replacement)
            last = m.end
        }
        sb.append(text, last, text.length)
        return sb.toString() to matches.size
    }

    /** Replaces only the first match. */
    fun replaceFirst(text: String, query: String, replacement: String, caseSensitive: Boolean = true): Pair<String, Int> {
        val match = findAll(text, query, caseSensitive).firstOrNull() ?: return text to 0
        return (text.substring(0, match.start) + replacement + text.substring(match.end)) to 1
    }
}
