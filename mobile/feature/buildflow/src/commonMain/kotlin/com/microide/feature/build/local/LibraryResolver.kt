package com.microide.feature.build.local

/** An Arduino library found on disk (1.5 `src/` layout or legacy flat layout). */
data class ResolvedLibrary(val name: String, val root: String, val includeDir: String, val sources: List<String>)

/**
 * Maps `#include <X.h>` to Arduino libraries the way arduino-cli does (first match wins, roots in priority
 * order: project/user libraries before the core's bundled ones) and follows includes transitively, so
 * `SD.h` also pulls in `SPI`.
 */
internal class LibraryResolver(private val host: BuildHost, private val roots: List<String>) {

    private val headerIndex: Map<String, ResolvedLibrary> by lazy { buildIndex() }

    fun resolve(initialIncludes: Set<String>): List<ResolvedLibrary> {
        val found = LinkedHashMap<String, ResolvedLibrary>()
        val queue = ArrayDeque(initialIncludes)
        val seen = HashSet<String>()
        while (queue.isNotEmpty()) {
            val header = queue.removeFirst()
            if (!seen.add(header)) continue
            val lib = headerIndex[header.substringAfterLast('/')] ?: continue
            if (found.containsKey(lib.root)) continue
            found[lib.root] = lib
            (lib.sources + host.list(lib.includeDir).filter { it.endsWith(".h") }.map { "${lib.includeDir}/$it" })
                .forEach { file -> host.readText(file)?.let { queue.addAll(includesOf(it)) } }
        }
        return found.values.toList()
    }

    private fun buildIndex(): Map<String, ResolvedLibrary> {
        val index = LinkedHashMap<String, ResolvedLibrary>()
        for (root in roots) {
            for (name in host.list(root).sorted()) {
                val dir = "$root/$name"
                if (!host.isDirectory(dir)) continue
                val lib = if (host.isDirectory("$dir/src")) {
                    ResolvedLibrary(name, dir, "$dir/src", walkSources("$dir/src", recursive = true))
                } else {
                    val utility = if (host.isDirectory("$dir/utility")) walkSources("$dir/utility", recursive = false) else emptyList()
                    ResolvedLibrary(name, dir, dir, walkSources(dir, recursive = false) + utility)
                }
                host.list(lib.includeDir).filter { it.endsWith(".h") || it.endsWith(".hpp") }.forEach { header ->
                    index.getOrPut(header) { lib }
                }
            }
        }
        return index
    }

    private fun walkSources(dir: String, recursive: Boolean): List<String> =
        host.list(dir).sorted().flatMap { name ->
            val path = "$dir/$name"
            when {
                host.isDirectory(path) -> if (recursive && name != "examples" && !name.startsWith(".")) walkSources(path, true) else emptyList()
                sourceKind(name) != null -> listOf(path)
                else -> emptyList()
            }
        }

    companion object {
        private val includeRegex = Regex("""^\s*#\s*include\s*[<"]([^>"]+)[>"]""", RegexOption.MULTILINE)
        fun includesOf(text: String): List<String> = includeRegex.findAll(text).map { it.groupValues[1] }.toList()
    }
}
