package com.microide.core.common.ai

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AiAssistantTest {

    private class RecordingProvider : AiProvider {
        var calls = 0
        var lastPayload: String? = null

        override suspend fun explainCode(minimizedSnippet: String, language: String): AiSuggestion {
            calls++
            lastPayload = minimizedSnippet
            return AiSuggestion(
                title = "Pin setup explanation",
                explanation = "Configures GPIO pin as output.",
                suggestedSnippet = "pinMode(LED_BUILTIN, OUTPUT);",
            )
        }

        override suspend fun explainBuildError(minimizedLog: String, boardFqbn: String): AiSuggestion {
            calls++
            lastPayload = minimizedLog
            return AiSuggestion(
                title = "Missing semicolon",
                explanation = "Add ';' at the end of line 12.",
            )
        }
    }

    @Test
    fun `blocks all provider calls when user consent is not granted`() = runTest {
        val provider = RecordingProvider()
        val service = AiAssistantService(provider) { AiConsentState.NOT_GRANTED }

        assertEquals(AiResult.ConsentRequired, service.explainCode("void setup() {}"))
        assertEquals(AiResult.ConsentRequired, service.explainBuildError("error: expected ';'", "arduino:avr:uno"))
        assertEquals(0, provider.calls)
    }

    @Test
    fun `redacts secrets and truncates context when consent is granted`() = runTest {
        val provider = RecordingProvider()
        val service = AiAssistantService(provider) { AiConsentState.GRANTED }

        val rawSketch = """
            const char* WIFI_PASS = "superSecretHomeWifi99";
            const char* API_KEY = "sk-live-abcdef1234567890";
            // Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret.sig
            void setup() { pinMode(2, OUTPUT); }
        """.trimIndent()

        val result = service.explainCode(rawSketch)
        val success = assertIs<AiResult.Success>(result)
        assertTrue(success.suggestion.advisoryOnly)
        assertEquals(1, provider.calls)

        val sent = provider.lastPayload.orEmpty()
        assertFalse(sent.contains("superSecretHomeWifi99"), "Wi-Fi password leaked: $sent")
        assertFalse(sent.contains("sk-live-abcdef1234567890"), "API key leaked: $sent")
        assertFalse(sent.contains("eyJhbGciOiJIUzI1NiJ9"), "Bearer token leaked: $sent")
        assertTrue(sent.contains("[REDACTED]"))
        assertTrue(sent.contains("pinMode(2, OUTPUT);"))
    }

    @Test
    fun `minimizer enforces maximum character budget`() {
        val longLog = "E".repeat(5_000)
        val minimized = AiContextMinimizer.minimize(longLog, maxChars = 256)
        assertTrue(minimized.length < 350)
        assertTrue(minimized.contains("truncated to 256 chars"))
    }
}
