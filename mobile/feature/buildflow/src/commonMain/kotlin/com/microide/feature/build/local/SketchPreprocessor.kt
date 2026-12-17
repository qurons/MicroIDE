package com.microide.feature.build.local

/** One source file of a sketch, path relative to the project root (e.g. `src/main.ino`). */
data class SketchSource(val path: String, val content: String) {
    val fileName: String get() = path.substringAfterLast('/')
    val extension: String get() = fileName.substringAfterLast('.', "").lowercase()
}

/** Result of [SketchPreprocessor.process]: the merged `.ino.cpp` plus the sketch's other compilable files. */
data class PreprocessedSketch(
    /** Merged translation unit for all `.ino` files (empty when the sketch has none). */
    val mergedCpp: String,
    /** Prototypes that were generated, for logs/tests. */
    val prototypes: List<String>,
    /** `.c` / `.cpp` / `.S` files compiled as-is. */
    val extraSources: List<SketchSource>,
    /** Headers copied next to the sources so `#include "x.h"` resolves. */
    val headers: List<SketchSource>,
    /** `<Header.h>` names included by any sketch file — drives library discovery. */
    val includes: Set<String>,
)

/**
 * Arduino sketch preprocessor (offline build spec, Step 2 "Preprocess .ino → .cpp"), mirroring arduino-cli:
 *
 * 1. All `.ino` files are concatenated, the main sketch first and the rest alphabetically, each preceded by a
 *    `#line 1 "<file>"` directive so compiler errors point at the user's file and line.
 * 2. `#include <Arduino.h>` is prepended.
 * 3. Forward declarations are generated for every top-level function definition and inserted just before
 *    the first function definition, so functions can be called before they are defined (as in the Arduino IDE).
 *
 * Pure Kotlin (commonMain) so it is fully unit-tested without a device.
 */
object SketchPreprocessor {

    private val headerExtensions = setOf("h", "hh", "hpp", "hxx", "inc", "tpp")
    private val sourceExtensions = setOf("c", "cpp", "cc", "cxx", "s")
    private val controlKeywords = setOf("if", "for", "while", "switch", "catch", "return", "sizeof", "else", "do")
    private val typeKeywords = listOf("struct", "class", "enum", "union", "namespace", "typedef", "template", "extern \"C\"")
    private val signature = Regex(
        """^([A-Za-z_][\w:<>,\s\*&]*?[\s\*&])([A-Za-z_]\w*)\s*\(([^()]*(?:\([^()]*\)[^()]*)*)\)\s*(const\s*)?(noexcept\s*)?$""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val includeRegex = Regex("""^\s*#\s*include\s*[<"]([^>"]+)[>"]""", RegexOption.MULTILINE)

    fun process(sources: List<SketchSource>, mainFileName: String = "main.ino"): PreprocessedSketch {
        val inoFiles = sources.filter { it.extension == "ino" || it.extension == "pde" }
        val main = inoFiles.firstOrNull { it.fileName == mainFileName } ?: inoFiles.minByOrNull { it.path }
        val ordered = listOfNotNull(main) + inoFiles.filter { it !== main }.sortedBy { it.path }

        val includes = sources.flatMap { src -> includeRegex.findAll(src.content).map { it.groupValues[1] } }.toSet()
        val extra = sources.filter { it.extension in sourceExtensions }
        val headers = sources.filter { it.extension in headerExtensions }
        if (ordered.isEmpty()) {
            return PreprocessedSketch("", emptyList(), extra, headers, includes)
        }

        // Concatenate, remembering the origin (file, 1-based line) of every merged line.
        val lines = ArrayList<String>()
        val origin = ArrayList<Pair<String, Int>>()
        for (file in ordered) {
            lines += "#line 1 \"${file.fileName}\""
            origin += file.fileName to 1
            file.content.replace("\r\n", "\n").split('\n').forEachIndexed { idx, line ->
                lines += line
                origin += file.fileName to idx + 1
            }
        }
        val merged = lines.joinToString("\n")
        val (prototypes, firstFunctionLine) = findPrototypes(merged)

        val out = StringBuilder()
        out.append("#include <Arduino.h>\n")
        lines.forEachIndexed { index, line ->
            if (index == firstFunctionLine && prototypes.isNotEmpty()) {
                prototypes.forEach { out.append(it).append('\n') }
                val (file, lineNo) = origin[index]
                out.append("#line ").append(lineNo).append(" \"").append(file).append("\"\n")
            }
            out.append(line).append('\n')
        }
        return PreprocessedSketch(out.toString(), prototypes, extra, headers, includes)
    }

    /**
     * Scans [code] for top-level function definitions. Returns the prototypes plus the 0-based line index of
     * the first definition's signature (where the prototypes must be inserted).
     */
    internal fun findPrototypes(code: String): Pair<List<String>, Int> {
        val clean = stripCommentsStringsAndDirectives(code)
        val prototypes = LinkedHashSet<String>()
        var firstLine = -1
        var depth = 0
        var segmentStart = 0 // start of the current top-level statement
        var i = 0
        while (i < clean.length) {
            when (clean[i]) {
                '{' -> {
                    if (depth == 0) {
                        val header = clean.substring(segmentStart, i)
                        val proto = toPrototype(header)
                        if (proto != null) {
                            prototypes += proto
                            if (firstLine < 0) {
                                val headerStart = segmentStart + (header.length - header.trimStart().length)
                                firstLine = clean.substring(0, headerStart).count { it == '\n' }
                            }
                        }
                    }
                    depth++
                }
                '}' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    if (depth == 0) segmentStart = i + 1
                }
                ';' -> if (depth == 0) segmentStart = i + 1
            }
            i++
        }
        return prototypes.toList() to firstLine
    }

    private fun toPrototype(rawHeader: String): String? {
        val header = rawHeader.replace(Regex("\\s+"), " ").trim()
        if (header.isEmpty() || header.contains('=') || header.contains('#')) return null
        if (typeKeywords.any { header.startsWith("$it ") || header == it }) return null
        val match = signature.matchEntire(header) ?: return null
        val returnType = match.groupValues[1].trim()
        val name = match.groupValues[2]
        if (name in controlKeywords || returnType.isEmpty()) return null
        if (returnType.endsWith("::") || header.substringBefore('(').contains("::")) return null // class methods
        if (returnType.split(' ').any { it in controlKeywords }) return null
        return "$header;"
    }

    /** Replaces comments, string/char literals and preprocessor lines with spaces, keeping newlines. */
    internal fun stripCommentsStringsAndDirectives(code: String): String {
        val out = StringBuilder(code.length)
        var i = 0
        var atLineStart = true
        while (i < code.length) {
            val c = code[i]
            val next = if (i + 1 < code.length) code[i + 1] else '\u0000'
            when {
                atLineStart && c == '#' -> {
                    // Preprocessor directive, with backslash continuations. Treated as a statement boundary.
                    while (i < code.length && code[i] != '\n') {
                        if (code[i] == '\\' && i + 1 < code.length && code[i + 1] == '\n') {
                            out.append("  \n"); i += 2; continue
                        }
                        out.append(' '); i++
                    }
                    out.setCharAt(out.length - 1, ';')
                    continue
                }
                c == '/' && next == '/' -> {
                    while (i < code.length && code[i] != '\n') { out.append(' '); i++ }
                    continue
                }
                c == '/' && next == '*' -> {
                    out.append("  "); i += 2
                    while (i < code.length && !(code[i] == '*' && i + 1 < code.length && code[i + 1] == '/')) {
                        out.append(if (code[i] == '\n') '\n' else ' '); i++
                    }
                    if (i < code.length) { out.append("  "); i += 2 }
                    continue
                }
                c == '"' || c == '\'' -> {
                    val quote = c
                    out.append(quote); i++
                    while (i < code.length && code[i] != quote && code[i] != '\n') {
                        if (code[i] == '\\' && i + 1 < code.length) { out.append("  "); i += 2; continue }
                        out.append(' '); i++
                    }
                    if (i < code.length && code[i] == quote) { out.append(quote); i++ }
                    continue
                }
            }
            out.append(c)
            if (c == '\n') atLineStart = true else if (!c.isWhitespace()) atLineStart = false
            i++
        }
        return out.toString()
    }
}
