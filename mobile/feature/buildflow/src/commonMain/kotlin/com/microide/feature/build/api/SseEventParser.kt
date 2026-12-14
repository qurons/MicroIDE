package com.microide.feature.build.api

/**
 * Pure Server-Sent Events (SSE) parser for the MI-115 `/api/v1/builds/{id}/logs/stream` endpoint.
 *
 * Parses `id:` and `data:` frames separated by blank lines (LF or CRLF), ignores comment lines (`:` prefix)
 * and empty frames, and optionally drops any duplicate/stale events whose sequence id is `<= afterSeq`
 * (MI-115 client-side de-duplication).
 */
object SseEventParser {

    fun parse(payload: String, afterSeq: Long? = null): List<BuildLogDto> {
        if (payload.isEmpty()) return emptyList()
        val events = mutableListOf<BuildLogDto>()
        val seen = mutableSetOf<Long>()
        var currentId: Long? = null
        val dataLines = mutableListOf<String>()
        var syntheticSeq = (afterSeq ?: -1L) + 1L

        fun flush() {
            if (dataLines.isEmpty()) {
                currentId = null
                return
            }
            val seq = currentId ?: syntheticSeq++
            val message = dataLines.joinToString("\n")
            dataLines.clear()
            currentId = null
            if (afterSeq != null && seq <= afterSeq) return
            if (!seen.add(seq)) return
            events += BuildLogDto(seq = seq, level = "INFO", message = message)
        }

        val normalized = payload.replace("\r\n", "\n").replace("\r", "\n")
        for (line in normalized.split('\n')) {
            if (line.isEmpty()) {
                flush()
                continue
            }
            if (line.startsWith(":")) continue // SSE comment / keep-alive
            val colon = line.indexOf(':')
            val field = if (colon == -1) line else line.substring(0, colon)
            val rawValue = if (colon == -1) "" else line.substring(colon + 1)
            val value = if (rawValue.startsWith(" ")) rawValue.substring(1) else rawValue
            when (field) {
                "id" -> currentId = value.trim().toLongOrNull()
                "data" -> dataLines += value
                else -> Unit // ignore event/retry or unknown fields
            }
        }
        flush()
        return events
    }
}
