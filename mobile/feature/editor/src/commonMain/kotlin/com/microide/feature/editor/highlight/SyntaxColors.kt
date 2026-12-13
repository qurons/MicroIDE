package com.microide.feature.editor.highlight

import androidx.compose.ui.graphics.Color
import com.microide.feature.editor.api.EditorTheme

/** Editor palette shared by all engines (Compose and native views read the same ARGB values). */
data class SyntaxColors(
    val background: Color,
    val text: Color,
    val gutterBackground: Color,
    val gutterText: Color,
    val currentLine: Color,
    val diagnosticError: Color,
    val tokens: Map<TokenType, Color>,
) {
    fun colorOf(type: TokenType): Color = tokens[type] ?: text

    companion object {
        val Light = SyntaxColors(
            background = Color(0xFFFCFCFA),
            text = Color(0xFF1F2328),
            gutterBackground = Color(0xFFF0F2F1),
            gutterText = Color(0xFF8A9390),
            currentLine = Color(0x1400897B),
            diagnosticError = Color(0xFFD32F2F),
            tokens = mapOf(
                TokenType.KEYWORD to Color(0xFF8E24AA),
                TokenType.TYPE to Color(0xFF00796B),
                TokenType.PREPROCESSOR to Color(0xFFB26A00),
                TokenType.ARDUINO_BUILTIN to Color(0xFF00838F),
                TokenType.FUNCTION to Color(0xFF1565C0),
                TokenType.NUMBER to Color(0xFFC2185B),
                TokenType.STRING to Color(0xFF2E7D32),
                TokenType.CHAR to Color(0xFF2E7D32),
                TokenType.COMMENT to Color(0xFF7A8580),
                TokenType.OPERATOR to Color(0xFF455A64),
            ),
        )

        val Dark = SyntaxColors(
            background = Color(0xFF14191A),
            text = Color(0xFFD8DEE0),
            gutterBackground = Color(0xFF1A2122),
            gutterText = Color(0xFF5F6B6A),
            currentLine = Color(0x1A53DBC9),
            diagnosticError = Color(0xFFFF6B6B),
            tokens = mapOf(
                TokenType.KEYWORD to Color(0xFFC792EA),
                TokenType.TYPE to Color(0xFF53DBC9),
                TokenType.PREPROCESSOR to Color(0xFFF7BD48),
                TokenType.ARDUINO_BUILTIN to Color(0xFF7FDBCA),
                TokenType.FUNCTION to Color(0xFF82AAFF),
                TokenType.NUMBER to Color(0xFFF78C6C),
                TokenType.STRING to Color(0xFFC3E88D),
                TokenType.CHAR to Color(0xFFC3E88D),
                TokenType.COMMENT to Color(0xFF6B7A78),
                TokenType.OPERATOR to Color(0xFF89DDFF),
            ),
        )

        fun of(theme: EditorTheme): SyntaxColors = if (theme == EditorTheme.DARK) Dark else Light
    }
}
