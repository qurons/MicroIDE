package com.microide.feature.editor.highlight

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * MI-160 Performance Profiling baseline for the 2,000-line embedded C++ sketch requirement:
 * verifies both cold full lexing and incremental single-line re-lexing meet responsive frame budgets.
 */
class PerformanceBaselineTest {

    private fun generateLargeSketch(lineCount: Int): List<String> = buildList(lineCount) {
        add("#include <Arduino.h>")
        add("/* Generated 2,000-line embedded telemetry benchmark sketch */")
        add("constexpr int LED_PIN = 2;")
        var fn = 0
        while (size < lineCount - 4) {
            add("void sensorHandler_$fn(int channel, float scale) {")
            add("    int raw = analogRead(channel); // sample ADC")
            add("    float voltage = (raw * scale) / 4095.0f;")
            add("    if (voltage > 2.5f) { digitalWrite(LED_PIN, HIGH); }")
            add("}")
            fn++
        }
        while (size < lineCount) {
            add("// padding line $size")
        }
    }

    @Test
    fun `2000-line sketch cold highlight and single-line incremental edit meet MI-160 budget`() {
        val lines = generateLargeSketch(2_000)
        assertEquals(2_000, lines.size)

        val highlighter = DocumentHighlighter()
        val markCold = TimeSource.Monotonic.markNow()
        val coldTokens = highlighter.highlightLines(lines)
        val coldElapsed = markCold.elapsedNow()

        assertEquals(2_000, coldTokens.size)
        assertEquals(2_000, highlighter.lastRelexedLineCount)
        assertTrue(coldElapsed < 2.seconds, "Cold 2000-line lexing took $coldElapsed")

        // Simulate a realistic typing edit on a single line in the middle of the 2,000-line sketch.
        val edited = lines.toMutableList()
        edited[1_000] = "    float voltage = (raw * scale * 1.05f) / 4095.0f; // edited"

        val markInc = TimeSource.Monotonic.markNow()
        val incTokens = highlighter.highlightLines(edited)
        val incElapsed = markInc.elapsedNow()

        assertEquals(1, highlighter.lastRelexedLineCount, "Expected exactly 1 line re-lexed")
        assertTrue(incElapsed < 1.seconds, "Incremental edit took $incElapsed")

        // Correctness gate: incremental output must match fresh full highlight token-for-token.
        val freshTokens = DocumentHighlighter().highlightLines(edited)
        assertEquals(freshTokens.size, incTokens.size)
        for (i in freshTokens.indices) {
            assertEquals(freshTokens[i].tokens, incTokens[i].tokens, "Tokens diverged at line $i")
            assertEquals(freshTokens[i].startState, incTokens[i].startState, "Start state diverged at line $i")
            assertEquals(freshTokens[i].endState, incTokens[i].endState, "End state diverged at line $i")
        }
    }
}
