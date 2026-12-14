package com.microide.feature.build.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** MI-115: pure SSE event parser — parses id/data frames, multi-line data, comments and client deduplication. */
class SseEventParserTest {

    @Test
    fun parsesStandardSpringSseFrames() {
        val payload = """
            id:0
            data:build queued

            id:1
            data:compiling sketch

            id:2
            data:linking firmware

        """.trimIndent()

        val events = SseEventParser.parse(payload)
        assertEquals(3, events.size)
        assertEquals(0L, events[0].seq)
        assertEquals("build queued", events[0].message)
        assertEquals(1L, events[1].seq)
        assertEquals("compiling sketch", events[1].message)
        assertEquals(2L, events[2].seq)
        assertEquals("linking firmware", events[2].message)
    }

    @Test
    fun dropsStaleAndDuplicateSequenceIds() {
        val payload = """
            id: 0
            data: build queued

            id: 1
            data: compiling

            id: 1
            data: compiling duplicate

            id: 2
            data: done
        """.trimIndent()

        val events = SseEventParser.parse(payload, afterSeq = 0L)
        assertEquals(listOf(1L, 2L), events.map { it.seq })
        assertEquals(listOf("compiling", "done"), events.map { it.message })
    }

    @Test
    fun handlesMultiLineDataCommentsAndCrlf() {
        val payload = ": keep-alive\r\nid:5\r\ndata:line one\r\ndata:line two\r\n\r\n"
        val events = SseEventParser.parse(payload)
        assertEquals(1, events.size)
        assertEquals(5L, events[0].seq)
        assertEquals("line one\nline two", events[0].message)
    }

    @Test
    fun emptyOrCommentOnlyPayloadReturnsEmptyList() {
        assertTrue(SseEventParser.parse("").isEmpty())
        assertTrue(SseEventParser.parse(": heartbeat\n\n").isEmpty())
    }
}
