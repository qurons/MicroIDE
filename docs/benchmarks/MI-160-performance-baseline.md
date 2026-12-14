# Performance Profiling Baseline (MI-160)

This report documents the automated performance baseline tests verifying MicroIDE's core responsiveness and memory bounds on host JVM (Apple Silicon macOS) alongside the target mobile budgets from `TASK_BACKLOG.md`.

## 1. Automated Benchmark Suites

| Benchmark | Test File | Workload | Target Budget | Result |
|---|---|---|---|---|
| **Editor Cold Lexing** | `mobile/feature/editor/src/commonTest/kotlin/com/microide/feature/editor/highlight/PerformanceBaselineTest.kt` | 2,000-line C++ embedded sketch (`DocumentHighlighter.highlightLines`) | `< 2,000 ms` cold; deterministic tokens | **PASS** (verified in `./gradlew testAndroidHostTest`) |
| **Editor Incremental Keystroke** | `PerformanceBaselineTest.kt` | Single-line edit at line 1,000 of 2,000-line file | Re-lexes **exactly 1 line** (`lastRelexedLineCount == 1`), byte-identical to full lex | **PASS** (verified in `./gradlew testAndroidHostTest`) |
| **Serial Monitor High-Throughput Burst** | `mobile/feature/usb/src/commonTest/kotlin/com/microide/feature/usb/monitor/SerialLogBufferPerformanceTest.kt` | 50,000 consecutive telemetry lines (`115200`-baud stress) | Bounded strictly at `5,000` entries, `dropped == 45,000`, `< 3,000 ms` | **PASS** (verified in `./gradlew testAndroidHostTest`) |

## 2. Memory & Architecture Safeguards

1. **Incremental Highlighting (`DocumentHighlighter`):** Reuses unchanged prefix and state-converged suffix line tokens on every keystroke, turning `O(N)` re-tokenization into `O(1)` per typed line outside multi-line comment toggles.
2. **Bounded Serial Buffer (`SerialLogBuffer`):** Uses `ArrayDeque` capped at `DEFAULT_MAX_ENTRIES = 5_000` with oldest-first eviction and explicit `dropped` & `pausedDroppedBytes` counters, preventing unbounded heap growth during continuous 115200-baud streams.
3. **Atomic Disk I/O (`AtomicDiskProjectFileStore`):** Writes to a sibling temporary file and renames atomically, avoiding partial writes while keeping project reads scoped to the active file.
4. **Device Profiling Gate (Android Profiler / Macrobenchmark):** Before Play Store Production promotion, capture Android Studio CPU/Memory trace on a mid-range physical Android phone (e.g. Pixel 6a / Galaxy A54) for cold start (< 1.5s) and 60fps scroll in `SoraEditorEngine` on a 2,000-line file.
