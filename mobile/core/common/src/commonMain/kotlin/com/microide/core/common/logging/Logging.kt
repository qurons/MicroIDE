package com.microide.core.common.logging

import com.microide.core.common.correlation.CorrelationId
import com.microide.core.common.time.EpochClock

enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/** One structured log record. [fields] are already redacted when an event reaches a [LogSink]. */
data class LogEvent(
    val timestampMillis: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val fields: Map<String, String> = emptyMap(),
    val correlationId: CorrelationId? = null,
    val throwable: Throwable? = null,
)

/** Output target (Logcat, NSLog, file, test buffer...). Platform sinks live in platform source sets. */
fun interface LogSink {
    fun write(event: LogEvent)
}

/**
 * Logging abstraction used by domain/data code (MI-011). Domain depends only on this interface,
 * never on a platform logger.
 */
interface Logger {
    val tag: String

    fun log(
        level: LogLevel,
        message: String,
        fields: Map<String, Any?> = emptyMap(),
        correlationId: CorrelationId? = null,
        throwable: Throwable? = null,
    )

    fun withTag(tag: String): Logger

    fun debug(message: String, fields: Map<String, Any?> = emptyMap(), correlationId: CorrelationId? = null) =
        log(LogLevel.DEBUG, message, fields, correlationId)

    fun info(message: String, fields: Map<String, Any?> = emptyMap(), correlationId: CorrelationId? = null) =
        log(LogLevel.INFO, message, fields, correlationId)

    fun warn(
        message: String,
        fields: Map<String, Any?> = emptyMap(),
        correlationId: CorrelationId? = null,
        throwable: Throwable? = null,
    ) = log(LogLevel.WARN, message, fields, correlationId, throwable)

    fun error(
        message: String,
        fields: Map<String, Any?> = emptyMap(),
        correlationId: CorrelationId? = null,
        throwable: Throwable? = null,
    ) = log(LogLevel.ERROR, message, fields, correlationId, throwable)
}

/**
 * Default [Logger]: filters by [minLevel], redacts sensitive fields (TAD §17–18: tokens, passwords,
 * source code and serial data never leave the device in logs) and forwards to [sinks].
 */
class StructuredLogger(
    override val tag: String,
    private val sinks: List<LogSink>,
    private val minLevel: LogLevel = LogLevel.INFO,
    private val clock: EpochClock = EpochClock.System,
    private val redactor: LogRedactor = LogRedactor.Default,
) : Logger {

    override fun log(
        level: LogLevel,
        message: String,
        fields: Map<String, Any?>,
        correlationId: CorrelationId?,
        throwable: Throwable?,
    ) {
        if (level < minLevel || sinks.isEmpty()) return
        val event = LogEvent(
            timestampMillis = clock.nowMillis(),
            level = level,
            tag = tag,
            message = message,
            fields = redactor.redact(fields),
            correlationId = correlationId,
            throwable = throwable,
        )
        sinks.forEach { sink ->
            // A failing sink must never crash the caller.
            runCatching { sink.write(event) }
        }
    }

    override fun withTag(tag: String): Logger = StructuredLogger(tag, sinks, minLevel, clock, redactor)
}

/** Replaces values of sensitive keys; key match is case-insensitive substring. */
class LogRedactor(private val sensitiveKeyParts: Set<String>) {

    fun redact(fields: Map<String, Any?>): Map<String, String> = fields.mapValues { (key, value) ->
        val lower = key.lowercase()
        if (sensitiveKeyParts.any { lower.contains(it) }) REDACTED else value.toString()
    }

    companion object {
        const val REDACTED = "[REDACTED]"

        val Default = LogRedactor(
            setOf(
                "password", "secret", "token", "authorization", "cookie", "apikey", "api_key",
                "sourcecode", "source_code", "content", "payload", "serialdata", "serial_data",
            ),
        )
    }
}

/** Discards everything — useful default for tests and previews. */
object NoOpLogger : Logger {
    override val tag: String = "noop"
    override fun log(
        level: LogLevel,
        message: String,
        fields: Map<String, Any?>,
        correlationId: CorrelationId?,
        throwable: Throwable?,
    ) = Unit

    override fun withTag(tag: String): Logger = this
}

/** Formats an event as a single human-readable line (used by platform sinks). */
fun LogEvent.formatLine(): String = buildString {
    append(message)
    if (fields.isNotEmpty()) {
        append(' ')
        append(fields.entries.joinToString(" ") { "${it.key}=${it.value}" })
    }
    correlationId?.let { append(" cid=").append(it.value) }
}
