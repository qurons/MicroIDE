package com.microide.core.common.logging

import com.microide.core.common.correlation.CorrelationId
import com.microide.core.common.time.EpochClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StructuredLoggerTest {

    private val events = mutableListOf<LogEvent>()
    private val sink = LogSink { events += it }
    private val clock = EpochClock { 1_000L }

    @Test
    fun eventsBelowMinLevelAreDropped() {
        val logger = StructuredLogger("test", listOf(sink), LogLevel.INFO, clock)
        logger.debug("hidden")
        logger.info("shown")
        logger.error("also shown")
        assertEquals(listOf("shown", "also shown"), events.map { it.message })
    }

    @Test
    fun eventCarriesTagTimestampAndCorrelationId() {
        val cid = CorrelationId.generate()
        StructuredLogger("build", listOf(sink), LogLevel.DEBUG, clock)
            .info("Build queued", mapOf("buildId" to 7), cid)
        val event = events.single()
        assertEquals("build", event.tag)
        assertEquals(1_000L, event.timestampMillis)
        assertEquals(cid, event.correlationId)
        assertEquals(mapOf("buildId" to "7"), event.fields)
    }

    @Test
    fun sensitiveFieldsAreRedacted() {
        StructuredLogger("auth", listOf(sink), LogLevel.DEBUG, clock).info(
            "login",
            mapOf(
                "accessToken" to "abc",
                "Password" to "p",
                "sourceCode" to "void setup(){}",
                "serial_data" to "RX",
                "userId" to "u1",
            ),
        )
        val fields = events.single().fields
        assertEquals(LogRedactor.REDACTED, fields["accessToken"])
        assertEquals(LogRedactor.REDACTED, fields["Password"])
        assertEquals(LogRedactor.REDACTED, fields["sourceCode"])
        assertEquals(LogRedactor.REDACTED, fields["serial_data"])
        assertEquals("u1", fields["userId"])
    }

    @Test
    fun failingSinkDoesNotBreakOtherSinksOrCaller() {
        val failing = LogSink { error("sink down") }
        StructuredLogger("t", listOf(failing, sink), LogLevel.DEBUG, clock).warn("still logged")
        assertEquals("still logged", events.single().message)
    }

    @Test
    fun withTagKeepsConfiguration() {
        val child = StructuredLogger("root", listOf(sink), LogLevel.WARN, clock).withTag("child")
        child.info("dropped")
        child.warn("kept")
        assertEquals("child", events.single().tag)
    }

    @Test
    fun formatLineIncludesFieldsAndCorrelationId() {
        val cid = CorrelationId.parse("0123456789abcdef0123456789abcdef")
        val line = LogEvent(0, LogLevel.INFO, "t", "msg", mapOf("a" to "1"), cid).formatLine()
        assertTrue(line.startsWith("msg a=1"))
        assertTrue(line.endsWith("cid=0123456789abcdef0123456789abcdef"))
    }

    @Test
    fun noOpLoggerAcceptsEverything() {
        NoOpLogger.error("ignored", throwable = IllegalStateException())
        assertTrue(events.isEmpty())
    }
}
