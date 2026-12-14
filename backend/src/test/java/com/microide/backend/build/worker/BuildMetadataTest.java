package com.microide.backend.build.worker;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class BuildMetadataTest {

    @Test
    void jsonContainsAllProvenanceFields() {
        BuildMetadata metadata = new BuildMetadata(
                "b1", "esp32:esp32:esp32s3", "abc123",
                new ToolchainInfo("1.6.0", "esp32:esp32", "4.0.0"),
                Instant.parse("2026-01-01T00:00:00Z"));

        String json = metadata.toJson();
        assertTrue(json.contains("\"buildId\":\"b1\""), json);
        assertTrue(json.contains("\"boardFqbn\":\"esp32:esp32:esp32s3\""), json);
        assertTrue(json.contains("\"firmwareSha256\":\"abc123\""), json);
        assertTrue(json.contains("\"cliVersion\":\"1.6.0\""), json);
        assertTrue(json.contains("\"coreId\":\"esp32:esp32\""), json);
        assertTrue(json.contains("\"coreVersion\":\"4.0.0\""), json);
        assertTrue(json.contains("\"builtAt\":\"2026-01-01T00:00:00Z\""), json);
    }
}
