package com.microide.core.common.correlation

import kotlin.jvm.JvmInline
import kotlin.random.Random

/**
 * Request/operation correlation ID (MI-011). Sent to the backend as `X-Correlation-Id` and attached to log
 * events so a mobile action can be traced through API → queue → worker (TAD §18).
 *
 * Format: 32 lowercase hex chars (128 random bits).
 */
@JvmInline
value class CorrelationId private constructor(val value: String) {
    override fun toString(): String = value

    companion object {
        const val HEADER: String = "X-Correlation-Id"
        private const val LENGTH = 32
        private val PATTERN = Regex("^[0-9a-f]{$LENGTH}$")

        fun generate(random: Random = Random.Default): CorrelationId {
            val bytes = random.nextBytes(LENGTH / 2)
            return CorrelationId(bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') })
        }

        /** Accepts only well-formed IDs so untrusted header values cannot inject into logs. */
        fun parse(raw: String?): CorrelationId? =
            raw?.trim()?.lowercase()?.takeIf { PATTERN.matches(it) }?.let(::CorrelationId)
    }
}
