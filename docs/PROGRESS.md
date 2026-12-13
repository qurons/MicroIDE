# MicroIDE — task holati

Oxirgi yangilanish: 2026-12-13. Status qoidalari: [TASK_BACKLOG.md §0.4](../TASK_BACKLOG.md).

| Task | Nomi | Status | Natija / izoh |
|---|---|---|---|
| MI-001 | Repository va hujjatlar baseline | DONE | `mobile/ backend/ build-worker/ infra/ docs/`, `.gitignore` (secret/artifact), `.editorconfig`, PR template, `CONTRIBUTING.md` |
| MI-002 | ADR'lar | DONE | `docs/adr/0001–0008` + ochiq masalalar; ADR-0006 (editor) va ADR-0007 mobile qismi `Proposed` — PoC kutadi |
| MI-003 | Dependency/version policy | DONE | `docs/VERSION_POLICY.md`, ikkala `libs.versions.toml`, dinamik versiya yo'q |
| MI-010 | KMP starter | PARTIAL | Android APK build bo'ladi, shared testlar o'tadi. **Qolgan:** iOS Xcode project macOS'da yaratilishi/tekshirilishi |
| MI-011 | Core result/error/logging | DONE | `core/common`: `AppResult`, `AppError`, `ErrorMapper`, `Logger`/`StructuredLogger`/`LogRedactor`, `CorrelationId`; 21 unit test |
| MI-013 | Design system | PARTIAL | Token'lar, light/dark, Loading/Error/Empty state'lar. **Qolgan:** button/text field/dialog komponentlari, contrast tekshiruvi |
| MI-100 | Spring Boot skeleton | DONE | Modul paketlari, profillar local/test/staging/prod, health + probes, secret'siz config |
| MI-102 | API standards | PARTIAL | `/api/v1`, Problem Details + correlationId/timestamp, `X-Correlation-Id` filter. **Qolgan:** pagination, validation error formati, OpenAPI |

## Oxirgi tekshiruv natijalari (2026-12-13, Windows 11)

| Buyruq | Natija |
|---|---|
| `mobile: ./gradlew :core:common:testAndroidHostTest :shared:testAndroidHostTest :androidApp:assembleDebug` | BUILD SUCCESSFUL, 24/24 test, `androidApp-debug.apk` |
| `backend: ./gradlew test` | BUILD SUCCESSFUL, 11/11 test (`-Xlint:all -Werror`) |

iOS target'lar Windows'da kompilyatsiya qilinmaydi — tekshirilmagan.

## Keyingi qadamlar (TASK_BACKLOG §15 tartibida)

1. **MI-030** — editor PoC (Sora Editor / Compose TextField / WebView+CodeMirror) → ADR-0006.
2. **MI-120** — Android USB discovery PoC.
3. **MI-012** — DI va navigation tanlovi.
4. **MI-014** — Room KMP vs SQLDelight PoC.
5. **MI-101** — PostgreSQL + Flyway + Testcontainers.
6. **MI-020/021** — `SPEC-PROJ-001` APPROVED bo'lgach (hozir DRAFT; PROJ-OQ-001 blocker).
