package com.microide.android.bench

import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.microide.feature.editor.api.CodeEditorController
import com.microide.feature.editor.api.EditorDocument
import com.microide.feature.editor.api.EditorRange
import com.microide.feature.editor.engine.EditorEngine
import com.microide.feature.editor.engine.platformEditorEngines
import com.microide.feature.editor.highlight.CppLexer
import com.microide.feature.editor.highlight.LexState
import com.microide.feature.editor.lab.SampleSources
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MI-030 editor benchmark. For every engine × document size it measures, through the shared
 * [CodeEditorController] contract:
 *  - load: `setDocument` → end of the second rendered frame;
 *  - scroll: 60 frames, each jumping ~1/60 of the document (FrameMetrics TOTAL_DURATION per frame);
 *  - typing: 60 frames, each inserting one character in the middle of the document;
 *  - Java + native heap growth after load.
 *
 * Build: `./gradlew :androidApp:assembleBenchmark` (R8, non-debuggable — debug numbers are not representative).
 * Run: `adb shell am start -n com.microide.android.benchmark/com.microide.android.bench.EditorBenchmarkActivity
 *       [--es engines sora,compose] [--es sizes 1000,10000]`. Results: logcat tag `MicroIDE-Bench` and
 * `files/editor-bench.md`.
 */
class EditorBenchmarkActivity : ComponentActivity() {

    private data class Current(val engine: EditorEngine, val controller: CodeEditorController, val lines: Int)

    private var current by mutableStateOf<Current?>(null)
    private var status by mutableStateOf("Starting…")

    private val frameDurationsMs = CopyOnWriteArrayList<Double>()
    @Volatile private var recording = false
    private lateinit var metricsThread: HandlerThread

    private val metricsListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        if (recording) frameDurationsMs += metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        metricsThread = HandlerThread("frame-metrics").also { it.start() }
        window.addOnFrameMetricsAvailableListener(metricsListener, Handler(metricsThread.looper))

        setContent {
            Column(Modifier.fillMaxSize().background(Color.White)) {
                BasicText(status, Modifier.padding(8.dp), style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp))
                val run = current
                if (run != null) {
                    key(run) { run.engine.Content(run.controller, Modifier.fillMaxSize()) }
                }
            }
        }

        val engineIds = intent.getStringExtra("engines")?.split(',')?.map { it.trim() }
        val engines = platformEditorEngines().filter { engineIds == null || it.id in engineIds }
        val sizes = intent.getStringExtra("sizes")?.split(',')?.map { it.trim().toInt() }
            ?: SampleSources.benchmarkLineCounts

        lifecycleScope.launch {
            delay(1_500) // let the activity settle
            val results = mutableListOf<String>()
            results += "| Engine | Lines | Lexer full pass ms | Load ms | Scroll p50/p90/max ms | Scroll >33ms | " +
                "Typing p50/p90/max ms | Typing >33ms | Heap Δ MB |"
            results += "|---|---|---|---|---|---|---|---|---|"
            // Warm-up: JIT/class loading for every engine, results discarded.
            val warmText = SampleSources.generate(WARMUP_LINES)
            for (engine in engines) {
                status = "Warm-up ${engine.id}…"
                runOne(engine, WARMUP_LINES, warmText, 0.0)
                current = null
                awaitFrame()
            }
            for (lines in sizes) {
                val text = SampleSources.generate(lines)
                val lexMs = measureLexer(text)
                for (engine in engines) {
                    status = "Running ${engine.id} @ $lines lines…"
                    val row = runOne(engine, lines, text, lexMs)
                    results += row
                    Log.i(TAG, row)
                    current = null
                    awaitFrame()
                    System.gc()
                    delay(1_000)
                }
            }
            val report = results.joinToString("\n")
            File(filesDir, "editor-bench.md").writeText(report + "\n")
            Log.i(TAG, "DONE\n$report")
            status = "Done. ${filesDir}/editor-bench.md\n$report"
        }
    }

    override fun onDestroy() {
        window.removeOnFrameMetricsAvailableListener(metricsListener)
        metricsThread.quitSafely()
        super.onDestroy()
    }

    private suspend fun runOne(engine: EditorEngine, lines: Int, text: String, lexMs: Double): String {
        val controller = engine.createController()
        current = Current(engine, controller, lines)
        repeat(3) { awaitFrame() }
        delay(300)

        val heapBefore = usedHeapBytes()
        val loadStart = SystemClock.elapsedRealtimeNanos()
        controller.setDocument(EditorDocument("bench.ino", text))
        awaitFrame()
        awaitFrame()
        val loadMs = (SystemClock.elapsedRealtimeNanos() - loadStart) / 1_000_000.0
        delay(1_500) // background highlighting (Sora) and GC settle
        val heapDeltaMb = (usedHeapBytes() - heapBefore) / (1024.0 * 1024.0)

        // Scroll: jump through the whole document, one step per frame.
        val scroll = recordFrames {
            val step = maxOf(1, lines / FRAMES)
            val deadline = SystemClock.elapsedRealtime() + PHASE_BUDGET_MS
            for (i in 1..FRAMES) {
                controller.scrollToLine(minOf(lines - 1, i * step))
                awaitFrame()
                if (SystemClock.elapsedRealtime() > deadline) break
            }
        }

        // Typing: one char per frame in the middle of the document.
        controller.scrollToLine(lines / 2)
        repeat(3) { awaitFrame() }
        val middle = text.length / 2
        val typing = recordFrames {
            val deadline = SystemClock.elapsedRealtime() + PHASE_BUDGET_MS
            for (i in 0 until FRAMES) {
                controller.replaceText(EditorRange(middle + i, middle + i), "x")
                awaitFrame()
                if (SystemClock.elapsedRealtime() > deadline) break
            }
        }

        return "| ${engine.id} | $lines | ${fmt(lexMs)} | ${fmt(loadMs)} | ${scroll.summary()} | ${scroll.jank()} | " +
            "${typing.summary()} | ${typing.jank()} | ${fmt(heapDeltaMb)} |"
    }

    private suspend fun recordFrames(block: suspend () -> Unit): List<Double> {
        frameDurationsMs.clear()
        recording = true
        block()
        delay(300) // FrameMetrics are delivered asynchronously
        recording = false
        return frameDurationsMs.toList()
    }

    private fun measureLexer(text: String): Double {
        val start = SystemClock.elapsedRealtimeNanos()
        var state = LexState.DEFAULT
        for (line in text.split('\n')) state = CppLexer.tokenizeLine(line, state).endState
        return (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
    }

    private fun usedHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        return rt.totalMemory() - rt.freeMemory() + Debug.getNativeHeapAllocatedSize()
    }

    private fun List<Double>.summary(): String {
        if (isEmpty()) return "n/a"
        val s = sorted()
        fun p(q: Double) = s[((s.size - 1) * q).toInt()]
        return "${fmt(p(0.5))}/${fmt(p(0.9))}/${fmt(s.last())}"
    }

    /** Frames that missed at least one extra vsync (emulator baseline frame is ~17-18 ms). */
    private fun List<Double>.jank(): String = "${count { it > SLOW_FRAME_MS }}/$size"

    private fun fmt(v: Double) = "%.1f".format(v)

    private companion object {
        const val TAG = "MicroIDE-Bench"
        const val FRAMES = 60
        const val SLOW_FRAME_MS = 33.4
        const val PHASE_BUDGET_MS = 20_000L
        const val WARMUP_LINES = 1_000
    }
}
