package com.microide.backend.build.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ArduinoCliCompilerTest {

    @Test
    void buildCommandTargetsFqbnAndOutputDir() {
        List<String> cmd = new ArduinoCliCompiler().buildCommand(
                new Compiler.CompileRequest("esp32:esp32:esp32s3", "proj/main.ino"), "/tmp/out");

        assertEquals("arduino-cli", cmd.get(0));
        assertEquals("compile", cmd.get(1));
        assertTrue(cmd.contains("--fqbn"));
        assertTrue(cmd.contains("esp32:esp32:esp32s3"));
        assertTrue(cmd.contains("--build-path"));
        assertTrue(cmd.contains("/tmp/out"));
        assertTrue(cmd.contains("--warnings"));
        assertEquals("proj/main.ino", cmd.get(cmd.size() - 1));
    }
}
