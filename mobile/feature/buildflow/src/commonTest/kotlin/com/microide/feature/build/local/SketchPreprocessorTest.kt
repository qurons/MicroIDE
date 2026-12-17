package com.microide.feature.build.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SketchPreprocessorTest {

    @Test
    fun prependsArduinoHeaderAndGeneratesPrototypesBeforeFirstFunction() {
        val main = """
            #include "pins.h"
            const int LED = 13; // led { not a block }
            void setup() {
              blinkTimes(3);
            }
            void loop() {}
            int blinkTimes(int n) {
              for (int i = 0; i < n; i++) { digitalWrite(LED, HIGH); }
              return n;
            }
        """.trimIndent()
        val out = SketchPreprocessor.process(listOf(SketchSource("src/main.ino", main), SketchSource("src/pins.h", "#pragma once")))

        assertEquals(listOf("void setup();", "void loop();", "int blinkTimes(int n);"), out.prototypes)
        val lines = out.mergedCpp.lines()
        assertEquals("#include <Arduino.h>", lines[0])
        assertEquals("#line 1 \"main.ino\"", lines[1])
        val protoIndex = lines.indexOf("int blinkTimes(int n);")
        val setupIndex = lines.indexOf("void setup() {")
        assertTrue(protoIndex in 1 until setupIndex, "prototypes must precede the first definition")
        assertTrue(lines[setupIndex - 1].startsWith("#line 3 "), "line numbering restored after prototypes")
        assertEquals(setOf("pins.h"), out.includes)
        assertEquals(1, out.headers.size)
    }

    @Test
    fun ignoresControlStatementsClassesMethodsStringsAndDefaultArgs() {
        val code = """
            struct Point { int x; int y; };
            class Led { public: void on() { state = true; } bool state; };
            void Led::off() { state = false; }
            namespace util { int twice(int v) { return v * 2; } }
            const char* msg = "void fake() { }";
            void withDefault(int a = 1) { }
            /* void commented() { } */
            static unsigned long *ptrFn(const char *s, int n) { return 0; }
            template <typename T> T maxOf(T a, T b) { return a > b ? a : b; }
        """.trimIndent()
        val (protos, _) = SketchPreprocessor.findPrototypes(code)
        assertEquals(listOf("static unsigned long *ptrFn(const char *s, int n);"), protos)
    }

    @Test
    fun mainSketchFirstThenOtherInoFilesAlphabetically() {
        val out = SketchPreprocessor.process(
            listOf(
                SketchSource("src/zeta.ino", "void z() {}"),
                SketchSource("src/main.ino", "void setup() {}\nvoid loop() {}"),
                SketchSource("src/alpha.ino", "void a() {}"),
                SketchSource("src/util.cpp", "int u() { return 1; }"),
            ),
        )
        val order = out.mergedCpp.lines().filter { it.startsWith("#line 1 ") }.distinct()
        assertEquals(listOf("#line 1 \"main.ino\"", "#line 1 \"alpha.ino\"", "#line 1 \"zeta.ino\""), order)
        assertEquals(listOf("src/util.cpp"), out.extraSources.map { it.path })
        assertFalse(out.mergedCpp.contains("int u()"))
    }

    @Test
    fun noInoFilesYieldsEmptyTranslationUnit() {
        val out = SketchPreprocessor.process(listOf(SketchSource("main.cpp", "int main() { return 0; }")))
        assertEquals("", out.mergedCpp)
        assertEquals(1, out.extraSources.size)
    }
}
