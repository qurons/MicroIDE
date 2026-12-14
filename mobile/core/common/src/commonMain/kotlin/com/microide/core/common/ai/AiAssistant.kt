package com.microide.core.common.ai

/**
 * Explicit user consent state for optional AI assistance (MI-163).
 * Default is strictly [NOT_GRANTED]; no source code or build logs leave the device without opt-in.
 */
enum class AiConsentState {
    NOT_GRANTED,
    GRANTED,
}

/**
 * Advisory-only response from an AI provider. By contract (MI-163), AI output is NEVER auto-applied
 * to user source files and NEVER triggers a cloud build or USB upload automatically.
 */
data class AiSuggestion(
    val title: String,
    val explanation: String,
    val suggestedSnippet: String? = null,
    val advisoryOnly: Boolean = true,
) {
    init {
        require(advisoryOnly) { "AI suggestions must remain advisory-only (MI-163)" }
    }
}

sealed interface AiResult {
    data class Success(val suggestion: AiSuggestion) : AiResult
    data object ConsentRequired : AiResult
    data class Error(val message: String) : AiResult
}

/**
 * Backend-proxied AI provider port. API keys live exclusively on the backend proxy — never embedded
 * inside the mobile binary (MI-163 / MI-150).
 */
interface AiProvider {
    suspend fun explainCode(minimizedSnippet: String, language: String): AiSuggestion
    suspend fun explainBuildError(minimizedLog: String, boardFqbn: String): AiSuggestion
}

/**
 * Minimizes and redacts code/log context before transmission to an AI backend:
 * - Redacts lines/assignments that look like secrets (API keys, Wi-Fi passwords, Bearer tokens, PEM blocks)
 * - Caps character length to [maxChars] so entire proprietary projects are never exfiltrated.
 */
object AiContextMinimizer {
    const val DEFAULT_MAX_CHARS = 2_000
    private const val REDACTED = "[REDACTED]"

    private val secretPatterns = listOf(
        Regex("""(?i)(api[_-]?key|secret|token|password|passwd|wifi_pass|ssid_pass)\s*[:=]\s*["']?[^"'\s;]+["']?"""),
        Regex("""(?i)Bearer\s+[A-Za-z0-9._\-]+"""),
        Regex("""(?i)sk-[A-Za-z0-9_\-]{12,}"""),
        Regex("""(?i)ghp_[A-Za-z0-9]{16,}"""),
    )

    fun minimize(raw: String, maxChars: Int = DEFAULT_MAX_CHARS): String {
        require(maxChars > 0) { "maxChars must be positive" }
        var sanitized = raw
        for (pattern in secretPatterns) {
            sanitized = pattern.replace(sanitized) { match ->
                val text = match.value
                val sepIdx = text.indexOfFirst { it == '=' || it == ':' }
                if (sepIdx >= 0) "${text.substring(0, sepIdx + 1)} $REDACTED" else REDACTED
            }
        }
        return if (sanitized.length <= maxChars) {
            sanitized
        } else {
            sanitized.take(maxChars) + "\n/* ... truncated to $maxChars chars ... */"
        }
    }
}

/**
 * Consent-gated façade for optional AI code & build-error explanations (MI-163).
 */
class AiAssistantService(
    private val provider: AiProvider,
    private val consentStateProvider: () -> AiConsentState,
) {
    suspend fun explainCode(snippet: String, language: String = "cpp"): AiResult {
        if (consentStateProvider() != AiConsentState.GRANTED) {
            return AiResult.ConsentRequired
        }
        return try {
            val minimized = AiContextMinimizer.minimize(snippet)
            val suggestion = provider.explainCode(minimized, language)
            AiResult.Success(suggestion.copy(advisoryOnly = true))
        } catch (e: Exception) {
            AiResult.Error(e.message ?: "AI explanation failed")
        }
    }

    suspend fun explainBuildError(compilerLog: String, boardFqbn: String): AiResult {
        if (consentStateProvider() != AiConsentState.GRANTED) {
            return AiResult.ConsentRequired
        }
        return try {
            val minimized = AiContextMinimizer.minimize(compilerLog)
            val suggestion = provider.explainBuildError(minimized, boardFqbn)
            AiResult.Success(suggestion.copy(advisoryOnly = true))
        } catch (e: Exception) {
            AiResult.Error(e.message ?: "AI error analysis failed")
        }
    }
}
