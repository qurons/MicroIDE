package com.microide.feature.build.offline

/**
 * Arduino `.ino` → `.cpp` sketch preprocessor (Task 1):
 * concatenates multi-file `.ino` sources, injects `#include <Arduino.h>` when absent, and generates
 * forward function prototypes so standard C++ compilers (`avr-gcc`, `xtensa-esp32s3-elf-gcc`) compile
 * Arduino sketches without requiring `arduino-builder`.
 */
object SketchPreprocessor {

    private val FUNC_DEF_REGEX = Regex(
        """(?m)^\s*([a-zA-Z_][\w\s\*&:<>]*?)\s+([a-zA-Z_]\w*)\s*\(([^;{}]*)\)\s*\{""",
    )

    private val CONTROL_KEYWORDS = setOf("if", "for", "while", "switch", "catch", "else", "return", "do")

    /**
     * Preprocesses one or more `.ino` files (keyed by path) into a single compilable `.cpp` translation unit.
     */
    fun preprocess(inoFiles: Map<String, String>): String {
        if (inoFiles.isEmpty()) return "#include <Arduino.h>\n"

        // Main sketch first (prefer main.ino / sketch.ino), remaining .ino files sorted alphabetically
        val ordered = inoFiles.entries.sortedWith(
            compareBy<Map.Entry<String, String>> { entry ->
                val lower = entry.key.lowercase()
                when {
                    lower.endsWith("main.ino") || lower.endsWith("sketch.ino") -> 0
                    else -> 1
                }
            }.thenBy { it.key },
        )

        val combined = ordered.joinToString(separator = "\n\n") { (path, content) ->
            "// --- $path ---\n${content.trimEnd()}"
        }

        val hasArduinoInclude = combined.contains("#include <Arduino.h>") || combined.contains("#include \"Arduino.h\"")
        val stripped = stripCommentsAndStrings(combined)

        val prototypes = buildList {
            for (match in FUNC_DEF_REGEX.findAll(stripped)) {
                val returnType = match.groupValues[1].trim()
                val name = match.groupValues[2].trim()
                val params = match.groupValues[3].trim().replace(Regex("\\s+"), " ")
                if (returnType.isEmpty() || name in CONTROL_KEYWORDS) continue
                if (returnType.startsWith("#") || returnType.contains("class ") || returnType.contains("struct ")) continue
                val proto = "$returnType $name($params);"
                if (proto !in this) add(proto)
            }
        }

        return buildString {
            if (!hasArduinoInclude) {
                appendLine("#include <Arduino.h>")
            }
            if (prototypes.isNotEmpty()) {
                appendLine("// Auto-generated forward declarations (MicroIDE Preprocessor)")
                prototypes.forEach { appendLine(it) }
                appendLine()
            }
            appendLine(combined)
        }
    }

    /** Replaces C/C++ comments and string literals with spaces so prototype scanning never matches inside them. */
    private fun stripCommentsAndStrings(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        while (i < src.length) {
            val c = src[i]
            val next = if (i + 1 < src.length) src[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    while (i < src.length && src[i] != '\n') {
                        out.append(' ')
                        i++
                    }
                }
                c == '/' && next == '*' -> {
                    out.append("  ")
                    i += 2
                    while (i + 1 < src.length && !(src[i] == '*' && src[i + 1] == '/')) {
                        out.append(if (src[i] == '\n') '\n' else ' ')
                        i++
                    }
                    if (i + 1 < src.length) {
                        out.append("  ")
                        i += 2
                    }
                }
                c == '"' || c == '\'' -> {
                    val quote = c
                    out.append(' ')
                    i++
                    while (i < src.length && src[i] != quote) {
                        if (src[i] == '\\' && i + 1 < src.length) {
                            out.append("  ")
                            i += 2
                        } else {
                            out.append(if (src[i] == '\n') '\n' else ' ')
                            i++
                        }
                    }
                    if (i < src.length) {
                        out.append(' ')
                        i++
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }
}
