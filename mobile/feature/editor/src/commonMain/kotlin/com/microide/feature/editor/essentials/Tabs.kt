package com.microide.feature.editor.essentials

/** Tab handling for the editor (MI-032). Expands tabs to spaces at per-line tab stops. */
object Tabs {

    fun expandTabs(text: String, tabWidth: Int = 4): String {
        val width = tabWidth.coerceAtLeast(1)
        val sb = StringBuilder(text.length)
        var column = 0
        for (ch in text) {
            when {
                ch == '\t' -> {
                    val next = (column / width + 1) * width
                    sb.append(" ".repeat(next - column))
                    column = next
                }
                ch == '\n' -> {
                    sb.append(ch)
                    column = 0
                }
                else -> {
                    sb.append(ch)
                    column++
                }
            }
        }
        return sb.toString()
    }
}
