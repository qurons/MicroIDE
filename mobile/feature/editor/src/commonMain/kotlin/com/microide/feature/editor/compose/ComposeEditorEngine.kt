package com.microide.feature.editor.compose

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.microide.feature.editor.api.CodeEditorController
import com.microide.feature.editor.api.EditorDiagnostic
import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.editor.api.EditorRange
import com.microide.feature.editor.api.EditorTheme
import com.microide.feature.editor.engine.EditorEngine
import com.microide.feature.editor.highlight.DocumentHighlighter
import com.microide.feature.editor.highlight.SyntaxColors
import com.microide.feature.editor.history.EditHistory
import com.microide.feature.editor.history.TextEdit
import androidx.compose.ui.text.TextRange as ComposeTextRange

/** Candidate A: pure Compose Multiplatform `BasicTextField` + [DocumentHighlighter]. Runs on Android and iOS. */
object ComposeEditorEngine : EditorEngine {
    override val id = "compose"
    override val displayName = "Compose BasicTextField"
    override val license = "Apache-2.0 (Compose Multiplatform)"

    override fun createController(): CodeEditorController = ComposeEditorController()

    @Composable
    override fun Content(controller: CodeEditorController, modifier: Modifier) {
        ComposeCodeEditor(controller as ComposeEditorController, modifier)
    }
}

class ComposeEditorController : CodeEditorController {

    var value: TextFieldValue by mutableStateOf(TextFieldValue(""))
        private set
    var activeTheme: EditorTheme by mutableStateOf(EditorTheme.LIGHT)
        private set
    var activeDiagnostics: List<EditorDiagnostic> by mutableStateOf(emptyList())
        private set
    internal var scrollTargetLine: Int? by mutableStateOf(null)

    internal val verticalScroll = ScrollState(0)
    internal val highlighter = DocumentHighlighter()
    /** State so the gutter (drawn in the draw phase) is invalidated when the text is re-laid out. */
    internal var layout: TextLayoutResult? by mutableStateOf(null)
    private val history = EditHistory()

    override val lineCount: Int get() = value.text.count { it == '\n' } + 1

    override fun setDocument(document: EditorDocument) {
        history.clear()
        highlighter.clear()
        value = TextFieldValue(document.text)
    }

    override fun currentText(): String = value.text

    override fun replaceText(range: EditorRange, text: String) {
        val old = value.text
        val edit = TextEdit(range.start, old.substring(range.start, range.end), text)
        history.record(edit)
        value = TextFieldValue(edit.applyTo(old), ComposeTextRange(edit.caretAfter))
    }

    fun onValueChange(newValue: TextFieldValue) {
        TextEdit.between(value.text, newValue.text)?.let(history::record)
        value = newValue
    }

    override fun setDiagnostics(items: List<EditorDiagnostic>) {
        activeDiagnostics = items
    }

    override fun setTheme(theme: EditorTheme) {
        activeTheme = theme
    }

    override fun currentSelection(): EditorRange =
        EditorRange(value.selection.min, value.selection.max)

    override fun undo(): Boolean = history.undo(value.text)?.let { (text, caret) ->
        value = TextFieldValue(text, ComposeTextRange(caret))
        true
    } ?: false

    override fun redo(): Boolean = history.redo(value.text)?.let { (text, caret) ->
        value = TextFieldValue(text, ComposeTextRange(caret))
        true
    } ?: false

    override fun scrollToLine(line: Int) {
        scrollTargetLine = line
    }
}

private val CodeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)

@Composable
private fun ComposeCodeEditor(controller: ComposeEditorController, modifier: Modifier) {
    val colors = SyntaxColors.of(controller.activeTheme)
    val textStyle = remember(colors) { CodeStyle.copy(color = colors.text) }
    val transformation = remember(controller, colors, controller.activeDiagnostics) {
        HighlightTransformation(controller.highlighter, colors, controller.activeDiagnostics)
    }
    val measurer = rememberTextMeasurer()
    val gutterWidth = (controller.lineCount.toString().length * 9 + 16).dp

    LaunchedEffect(controller.scrollTargetLine) {
        val line = controller.scrollTargetLine ?: return@LaunchedEffect
        val layout = controller.layout ?: return@LaunchedEffect
        val clamped = line.coerceIn(0, layout.lineCount - 1)
        controller.verticalScroll.scrollTo(layout.getLineTop(clamped).toInt())
        controller.scrollTargetLine = null
    }

    val gutterStyle = remember(colors) { CodeStyle.copy(color = colors.gutterText) }
    Row(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(controller.verticalScroll)
            // The gutter is drawn behind the whole (scrolling) row: a child cannot use fillMaxHeight inside
            // verticalScroll, and only the visible line numbers are measured/drawn instead of one huge text block.
            .drawBehind {
                val gutterPx = gutterWidth.toPx()
                drawRect(colors.gutterBackground, size = Size(gutterPx, size.height))
                val layout = controller.layout ?: return@drawBehind
                if (layout.lineCount == 0) return@drawBehind
                val top = controller.verticalScroll.value.toFloat()
                val bottom = top + controller.verticalScroll.viewportSize
                var line = layout.getLineForVerticalPosition(top)
                while (line < layout.lineCount && layout.getLineTop(line) <= bottom) {
                    drawText(
                        textMeasurer = measurer,
                        text = (line + 1).toString(),
                        topLeft = Offset(8.dp.toPx(), layout.getLineTop(line)),
                        style = gutterStyle,
                    )
                    line++
                }
            }
            .semantics { contentDescription = "Code editor" },
    ) {
        Spacer(Modifier.width(gutterWidth))
        BasicTextField(
            value = controller.value,
            onValueChange = controller::onValueChange,
            textStyle = textStyle,
            cursorBrush = SolidColor(colors.text),
            visualTransformation = transformation,
            onTextLayout = { controller.layout = it },
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 24.dp),
        )
    }
}

/** Builds the highlighted [AnnotatedString]. O(document) per change — this is what MI-030 measures. */
private class HighlightTransformation(
    private val highlighter: DocumentHighlighter,
    private val colors: SyntaxColors,
    private val diagnostics: List<EditorDiagnostic>,
) : VisualTransformation {

    private val styles = colors.tokens.mapValues { (_, color) -> SpanStyle(color = color) }
    private val errorStyle = SpanStyle(textDecoration = TextDecoration.Underline, color = colors.diagnosticError)

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val lines = highlighter.highlight(raw)
        val builder = AnnotatedString.Builder(raw)
        var lineStart = 0
        for (lineTokens in lines) {
            for (token in lineTokens.tokens) {
                val style = styles[token.type] ?: continue
                builder.addStyle(style, lineStart + token.start, lineStart + token.end)
            }
            val nl = raw.indexOf('\n', lineStart)
            lineStart = if (nl < 0) raw.length else nl + 1
        }
        diagnostics.forEach { d ->
            if (d.range.end <= raw.length) builder.addStyle(errorStyle, d.range.start, d.range.end)
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean = other is HighlightTransformation &&
        other.highlighter === highlighter && other.colors == colors && other.diagnostics == diagnostics

    override fun hashCode(): Int = highlighter.hashCode() * 31 + colors.hashCode()
}
