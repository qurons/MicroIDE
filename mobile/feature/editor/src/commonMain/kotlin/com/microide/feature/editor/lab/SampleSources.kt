package com.microide.feature.editor.lab

/**
 * Deterministic Arduino/C++ benchmark sources (MI-030, TAD §7.2: 10k/50k/100k lines). The same generator
 * feeds every editor candidate so measurements are comparable.
 */
object SampleSources {

    val benchmarkLineCounts: List<Int> = listOf(1_000, 10_000, 50_000, 100_000)

    private val header = listOf(
        "/*",
        " * MicroIDE editor benchmark sketch.",
        " * Generated file - content is synthetic but lexically realistic.",
        " */",
        "#include <Arduino.h>",
        "#include \"config.h\"",
        "",
        "#define LED_PIN 13",
        "static const uint32_t kBaud = 115200UL;",
        "",
    )

    private val block = listOf(
        "// Function %d: blink and report state",
        "void task%d(uint8_t pin, int count) {",
        "    for (int i = 0; i < count; ++i) {",
        "        digitalWrite(pin, (i %% 2 == 0) ? HIGH : LOW);",
        "        float ratio = i / 3.5f + 0x1F; /* mixed literals */",
        "        Serial.println(\"task%d tick \" + String(i));",
        "        if (ratio > 1e3) { delay(10); }",
        "    }",
        "    char sep = ';';",
        "}",
        "",
    )

    fun generate(lineCount: Int): String {
        require(lineCount > 0) { "lineCount must be positive" }
        val sb = StringBuilder(lineCount * 40)
        var lines = 0
        fun add(line: String) {
            if (lines >= lineCount) return
            if (lines > 0) sb.append('\n')
            sb.append(line)
            lines++
        }
        header.forEach(::add)
        var n = 0
        while (lines < lineCount) {
            block.forEach { add(it.replace("%d", n.toString()).replace("%%", "%")) }
            n++
        }
        return sb.toString()
    }
}
