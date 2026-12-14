# feature:editor

Kod muharriri moduli. Hozircha MI-030 PoC holatida: ikkita engine bir xil contract orqali solishtiriladi.

| Paket | Mazmun |
|---|---|
| `api/` | `CodeEditorController` — editor adapter chegarasi (TAD §4.5). Feature kodi faqat shuni ishlatadi |
| `highlight/` | `CppLexer` (C/C++/Arduino, qatorma-qator), `DocumentHighlighter` (incremental), `SyntaxColors` |
| `history/` | `EditHistory` — diff asosidagi undo/redo (native history'si yo'q engine'lar uchun) |
| `engine/` | `EditorEngine` + `platformEditorEngines()` (expect/actual) |
| `compose/` | A nomzod: Compose `BasicTextField` + highlighter (Android + iOS) |
| `androidMain/sora/` | B nomzod: Sora Editor 0.24.7 (`AndroidView`), `CppLexer` asosidagi `Language` |
| `lab/` | `SampleSources` (deterministik benchmark fayllari), `EditorLabScreen` |

Natija va qaror: [ADR-0006](../../../docs/adr/0006-editor-selection.md),
o'lchovlar: [docs/benchmarks/MI-030-editor.md](../../../docs/benchmarks/MI-030-editor.md).

## Benchmark

```bash
./gradlew :androidApp:assembleBenchmark            # R8, non-debuggable
adb install -r androidApp/build/outputs/apk/benchmark/androidApp-benchmark.apk
adb shell am start -n com.microide.android.benchmark/com.microide.android.bench.EditorBenchmarkActivity \
    --es engines sora,compose --es sizes 1000,10000,50000,100000
adb logcat -s MicroIDE-Bench:I                      # yoki: files/editor-bench.md
```

Debug build'da o'lchamang — Compose debug rejimida bir necha baravar sekin.

## MI-031 — editor integration (`.../integration`)

`EditorFileBinding` — MI-030 `CodeEditorController` ↔ MI-022 `ProjectFileStore` bog'lanishi: open (setDocument
+ saved baseline), `onEditorChanged` (dirty = currentText != saved), `save`/`saveAs` (store orqali, faqat
muvaffaqiyatda dirty tozalanadi), `release()` (lifecycle). `ProjectEditorScreen` engine + binding + Save +
dirty indicator + DisposableEffect release. Testlar `FakeEditorController` + `InMemoryProjectFileStore` bilan
(screen rotate/recreate state va real Sora AndroidView device tasdig'i MI-155'ga qoldirilgan).

## MI-032 — editor essentials (`.../essentials`)

Sof, testlanadigan tahrirlovchi funksiyalari: `LineIndex` (line numbers / offset↔line-col),
`AutoIndent` (leading + `{`→indent), `FindReplace` (findAll/replaceFirst/replaceAll), `BracketMatcher`
(depth-count matching), `Tabs` (tab-stop expansion). Undo/redo MI-030 `EditHistory`da. Bular
`CodeEditorController`ga UI darajasida ulanadi (gutter/keypress); keyboard/IME va device tasdig'i MI-155.

## MI-033 — editor advanced (`.../advanced`)

Provider abstraction + sof impl: `CompletionProvider` (Keyword/Symbol/Composite), `DiagnosticsProvider` +
`IncrementalAnalyzer` (CppLexer asosida unbalanced-brace diagnostics, per-line token cache → incremental==full),
`CodeFolding.foldRegions` (brace), `SnippetLibrary`/`Snippet.expand` (`${N:default}`), `SymbolIndex`
(function/variable navigatsiyasi). UI (popup/gutter) va real Sora hook + LSP provider + device MI-155.
