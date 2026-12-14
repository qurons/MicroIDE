# Architecture Decision Records

Format: `NNNN-sarlavha.md` — Context, Decision, Alternatives, Consequences. Status: `Proposed`, `Accepted`,
`Superseded by ADR-XXXX`, `Deprecated`. Qabul qilingan ADR o'zgartirilmaydi — yangi ADR bilan almashtiriladi.

| ADR | Qaror | Status | Manba |
|---|---|---|---|
| [0001](0001-android-first.md) | Android-first, iOS keyinroq | Accepted | TAD ADR-001 |
| [0002](0002-kmp-compose-multiplatform.md) | Kotlin Multiplatform + Compose Multiplatform | Accepted | TAD ADR-002 |
| [0003](0003-backend-modular-monolith.md) | Spring Boot modular monolith | Accepted | TAD ADR-003 |
| [0004](0004-build-worker-isolation.md) | Build worker alohida, izolyatsiyalangan deployable | Accepted | TAD ADR-004 |
| [0005](0005-hybrid-build.md) | Hybrid build (cloud birinchi, local keyin) | Accepted | TAD ADR-005 |
| [0006](0006-editor-selection.md) | Code editor: Android — Sora Editor; Compose TextField rad etildi; iOS keyinroq | Accepted (Android) | TAD §7, MI-030 |
| [0007](0007-database-and-storage.md) | PostgreSQL + S3-compatible object storage; mobil DB PoC | Accepted (backend) / Superseded by [ADR-0010](0010-mobile-local-database.md) (mobile) | TAD ADR-006, MI-014 |
| [0008](0008-mobile-module-structure.md) | Mobil Gradle modul tuzilishi va AGP 9 KMP plugin | Accepted | MI-010 |
| [0009](0009-di-and-navigation.md) | Mobil DI: manual AppGraph + CompositionLocal; navigation: typed back-stack Navigator (Koin/Voyager — upgrade yo'li) | Accepted | MI-012 |
| [0010](0010-mobile-local-database.md) | Mobil lokal DB: SQLDelight 2.4.1 (Room KMP rad etildi — KSP/toolchain risk); Preferences abstraksiyasi | Accepted | MI-014 |

## Ochiq masalalar (PoC talab qiladi)

| # | Masala | Task | Blocker? |
|---|---|---|---|
| 1 | iOS editor komponenti: WKWebView+CodeMirror yoki o'z editor (Android — Sora, ADR-0006 hal qilingan) | iOS PoC | Yo'q |
| 2 | Android'da local Arduino compiler (texnik + litsenziya) | — | Yo'q (cloud build birinchi) |
| 3 | ESP32-S3 USB serial driver va flashing library | MI-121, MI-124 | Ha — upload uchun |
| 4 | Build queue: PostgreSQL / Redis / broker | MI-113 | Ha — MI-113 uchun |
| 5 | Object storage provider | MI-104 | Yo'q (S3 API abstraksiya) |
| 6 | Auth: managed OIDC yoki Spring Security | MI-103 | Ha — cloud feature'lar uchun |
| 7 | ~~Mobil DB: Room KMP yoki SQLDelight~~ → **hal qilindi: SQLDelight 2.4.1** (Room KMP KSP/toolchain riski bilan rad etildi) | MI-014 | Yo'q — [ADR-0010](0010-mobile-local-database.md) |
| 8 | iOS BLE/USB workflow | MI-162 | Yo'q |
| 9 | Library/board package trust policy | MI-043, MI-130 | Ha — release uchun |
| 10 | AI provider, privacy, narx | MI-163 | Yo'q |
| 11 | ~~DI framework (Koin yoki qo'lda)~~ → **hal qilindi: manual AppGraph + typed Navigator** (Koin/Voyager upgrade yo'li) | MI-012 | Yo'q — [ADR-0009](0009-di-and-navigation.md) |
| 12 | PROJ-OQ-001: app-private storage yoki SAF ham | SPEC-PROJ-001 | Ha — MI-021 uchun |
