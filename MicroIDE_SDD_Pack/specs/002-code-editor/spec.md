# SPEC-EDITOR-001 — Code Editor Core

**Version:** 1.0 | **Status:** APPROVED | **Priority:** P0  
**Tasks:** MI-030–MI-033 | **TAD:** Sections 4, 7

## Problem and goals
MicroIDE foydalanuvchiga embedded source fayllarini mobil qurilmada tahrirlash imkonini beradi. C/C++ syntax highlighting, saqlash, dirty state va mobil keyboard qo‘llab-quvvatlanadi.

## Non-goals
MVP’da to‘liq clangd/LSP, debugging, visual circuit editor yoki collaborative editing.

## Functional requirements

| ID | Requirement | Priority |
|---|---|---|
| EDIT-FR-001 | Editor shall open supported text source files from the active project. | P0 |
| EDIT-FR-002 | Editor shall display C/C++ syntax highlighting for configured extensions. | P0 |
| EDIT-FR-003 | Editor shall expose dirty state when content differs from persisted content. | P0 |
| EDIT-FR-004 | Editor shall support save, undo and redo. | P0 |
| EDIT-FR-005 | Editor shall support find and replace in the active document. | P0 |
| EDIT-FR-006 | Editor shall support line numbers and configurable font size. | P0 |
| EDIT-FR-007 | Editor shall not block the UI thread during document load/save. | P0 |
| EDIT-FR-008 | Editor shall preserve document buffers when switching tabs. | P0 |
| EDIT-FR-009 | Editor shall show save failures and allow retry. | P0 |
| EDIT-FR-010 | Editor shall support multiple open tabs. | P1 |

## Quality requirements
- EDIT-NFR-001: Typing in the approved benchmark project must not cause visible UI stalls on the minimum supported Android test device.
- EDIT-NFR-002: Editor selection must pass PoC for license, platform support, keyboard behavior and memory.
- EDIT-NFR-003: Dirty content must never be silently discarded.

## Acceptance scenarios

### EDIT-AT-001 — Open and edit
**Given** a project contains `.ino` or `.cpp`  
**When** the user opens and edits it  
**Then** syntax highlighting is displayed and document becomes dirty.

### EDIT-AT-002 — Save
**Given** the document is dirty  
**When** Save is invoked  
**Then** current content is persisted and dirty state clears only after confirmed success.

### EDIT-AT-003 — Save failure
**Given** storage returns a write error  
**When** Save is invoked  
**Then** in-memory content remains and a retryable error is shown.

### EDIT-AT-004 — Switch tabs
**Given** two files are open and one is dirty  
**When** the user switches tabs  
**Then** both buffers remain and dirty state is visible.

## Test plan
Unit: state/dirty logic. Integration: editor-to-repository save. UI: keyboard, selection, tabs, find/replace. Performance: agreed benchmark. Accessibility: labels and scalable text.

## Open questions (Resolved for v1.0)
- **Editor engine:** Accepted via ADR-0006 — Sora Editor (`0.24.7`) on Android; Compose KMP editor fallback on iOS.
- **Minimum Android API:** API 26 (`android-minSdk = 26`).
- **Benchmark threshold:** Measured in `docs/benchmarks/MI-030-editor.md` & `MI-160` (2,000-line C++ file incremental lexing + scroll).

## Change history
- **1.0 (2026-12-14):** Resolved open questions via ADR-0006 & MI-030 benchmark; promoted `DRAFT → APPROVED`.
