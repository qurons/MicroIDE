package com.microide.core.common.correlation

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CorrelationIdTest {

    @Test
    fun generatedIdIs32LowercaseHexChars() {
        val id = CorrelationId.generate()
        assertEquals(32, id.value.length)
        assertTrue(id.value.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun generatedIdsAreUnique() {
        val ids = List(1_000) { CorrelationId.generate().value }.toSet()
        assertEquals(1_000, ids.size)
    }

    @Test
    fun generationIsDeterministicWithSeededRandom() {
        assertEquals(CorrelationId.generate(Random(7)), CorrelationId.generate(Random(7)))
        assertNotEquals(CorrelationId.generate(Random(7)), CorrelationId.generate(Random(8)))
    }

    @Test
    fun parseAcceptsWellFormedAndNormalisesCase() {
        val raw = "0123456789ABCDEF0123456789abcdef"
        val parsed = assertNotNull(CorrelationId.parse("  $raw "))
        assertEquals(raw.lowercase(), parsed.value)
        assertEquals(parsed, CorrelationId.parse(parsed.value))
    }

    @Test
    fun parseRejectsMalformedOrInjectedValues() {
        assertNull(CorrelationId.parse(null))
        assertNull(CorrelationId.parse(""))
        assertNull(CorrelationId.parse("abc"))
        assertNull(CorrelationId.parse("0123456789abcdef0123456789abcdeg"))
        assertNull(CorrelationId.parse("0123456789abcdef0123456789abcdef\nFAKE LOG LINE"))
    }
}
