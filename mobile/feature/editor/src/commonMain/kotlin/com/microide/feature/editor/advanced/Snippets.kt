package com.microide.feature.editor.advanced

/**
 * A code snippet with `${N}` / `${N:default}` placeholders (MI-033). [expand] substitutes provided values or
 * the inline default, producing insertable text (tab stops become the remaining placeholders).
 */
data class Snippet(val name: String, val description: String, val body: String) {

    fun expand(values: Map<String, String> = emptyMap()): String = PLACEHOLDER.replace(body) { match ->
        val index = match.groupValues[1]
        val fallback = match.groupValues[2]
        values[index] ?: fallback
    }

    private companion object {
        val PLACEHOLDER = Regex("""\$\{(\d+)(?::([^}]*))?}""")
    }
}

object SnippetLibrary {

    val all: List<Snippet> = listOf(
        Snippet("setup", "Arduino setup() skeleton", "void setup() {\n\t\${1}\n}"),
        Snippet("loop", "Arduino loop() skeleton", "void loop() {\n\t\${1}\n}"),
        Snippet("for", "for loop", "for (int \${1:i} = 0; \${1:i} < \${2:n}; \${1:i}++) {\n\t\${3}\n}"),
        Snippet("if", "if block", "if (\${1:condition}) {\n\t\${2}\n}"),
        Snippet("pinmode", "pinMode call", "pinMode(\${1:LED_BUILTIN}, \${2:OUTPUT});"),
    )

    private val byName = all.associateBy { it.name }

    fun byName(name: String): Snippet? = byName[name]

    fun matching(prefix: String): List<Snippet> =
        if (prefix.isEmpty()) all else all.filter { it.name.startsWith(prefix) }
}
