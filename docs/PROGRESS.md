# MicroIDE — task holati

Oxirgi yangilanish: 2026-12-14. Status qoidalari: [TASK_BACKLOG.md §0.4](../TASK_BACKLOG.md).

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
| MI-030 | Editor technology evaluation | DONE | `feature/editor`: Sora vs Compose PoC, `CppLexer`/incremental highlighter/undo, Editor Lab ekrani, benchmark ([natijalar](benchmarks/MI-030-editor.md)). Qaror: Android — Sora ([ADR-0006](adr/0006-editor-selection.md), Accepted). iOS holati ADR'da qayd etilgan. Real qurilma o'lchovi va IME tekshiruvi MI-031 boshiga o'tkazildi |
| MI-120 | Android USB discovery PoC | PARTIAL | `feature/usb`: `UsbDeviceSource` contract, `AndroidUsbDeviceSource` (UsbManager + attach/detach/permission broadcast), chipset katalogi (CP210x/CH340/FTDI/PL2303/ESP/Arduino/CDC), board geyristikasi, `reduceUsbState`, USB Discovery Lab ekrani. Sof logika unit-testlangan (permission-denied + detach fake-transport bilan). **Qolgan:** real USB serial board'da attach/permission/detach tasdiqi (bu muhitda USB Host yo'q) — MI-121/MI-155 boshiga |
| MI-121 | USB serial transport adapter | PARTIAL | `feature/usb/serial`: `SerialTransport` contract, `SerialSettings`/`LineEnding`/`SerialFrameDecoder`/`ByteFormatter`/`SerialDriverPlanner` (sof, testlangan), `EchoLoopbackTransport` (two-way + clean close), Android **framework-only `CdcAcmSerialTransport`** (ESP32-S3 native + Uno R3, tashqi libsiz). Baholash + moslik matritsasi: [notes/MI-121-serial.md](notes/MI-121-serial.md). **Qolgan:** vendor chip drayverlari (CH340/CP210x/FTDI/PL2303 — JitPack ADR yoki qo'lda) va real-hardware bulk/control tasdig'i (MI-155) |
| MI-122 | Serial Monitor UI | PARTIAL | `feature/usb/monitor`: `SerialMonitor` + `SerialLogBuffer` (bounded ring, drop-accounting/backpressure, pause, timestamp, ASCII/HEX, export), `SerialMonitorScreen` (live RX/TX, baud chips, pause/resume/clear/export, TX input + line-ending), routing + Workspace kartasi. PoC `EchoLoopbackTransport` bilan ishlaydi (qurilmada ishlash uchun). Testlangan: buffer + monitor integration (two-way echo, pause-drop, clear, disconnect status). **Qolgan:** real `CdcAcmSerialTransport`ga ulanish + qurilmada uzluksiz log UI sinovi (MI-155) |
| MI-012 | DI va navigation tanlovi | DONE | `shared/app/di`: manual `AppGraph` + `LocalAppGraph` (CompositionLocal); `shared/app/navigation`: typed `Route` + `Navigator` back-stack; `App()` startup graph + `NavHost`; `SerialMonitorScreen` endi monitor'ni DI orqali oladi; `MainActivity` Application loggeri bilan graph quradi. Qaror: Koin/Voyager emas — dependency-free, testlanadigan ([ADR-0009](adr/0009-di-and-navigation.md), Accepted). Testlangan: `NavigatorTest` (push/pop/replace/popToRoot/no-op), `AppGraphTest` (singleton/logger). Koin/Voyager upgrade triggerlari ADR'da |
| MI-014 | Local database va preferences PoC | DONE | `core/db`: **SQLDelight 2.4.1** (Maven Central, KMP, KSP'siz). `project.sq` sxema + `migrations/1.sqm` (v1→v2 boardFqbn), `ProjectRepository` CRUD, `Preferences`/`InMemoryPreferences` abstraksiyasi. Platform driverlar: android-driver / native-driver(ios) / sqlite-driver(test). Qaror + Room KMP taqqoslash: [ADR-0010](adr/0010-mobile-local-database.md), Accepted. Testlangan (macOS, real JVM SQLite): CRUD 4 + migration 1 + preferences 2. **MI-021:** `expect/actual createDatabase()`, domain mapping, file-backed preferences |
| MI-101 | PostgreSQL integration | DONE | Backend: `spring-boot-starter-data-jdbc` + `spring-boot-starter-flyway` + `flyway-database-postgresql` + postgresql driver + Testcontainers. `V1__baseline.sql` (project jadvali), datasource/flyway config (local env-driven), `application-test.yml`da DB autoconfig exclude (web testlar DB'siz). `DatabaseMigrationTest` real **PostgreSQL 17** konteynerida Flyway baseline + project CRUD tekshiradi. Migration policy: [notes/MI-101-database.md](notes/MI-101-database.md). Backend **13/13 test** (macOS, Docker). Docker Hub registry'ga chiqish yo'q → `ryuk.disabled=true` + lokal `postgres:17-alpine` |
| MI-123 | Firmware uploader abstraction | DONE | `feature/usb/upload`: `FirmwareUploader` contract (protocol / supports / upload→`UploadResult`), `UploadProtocol` (ESP_SERIAL / AVR_STK500, `fromFqbn`), `UploadOptions` (baud/verify/reset/flashAddress/timeout/chunk, validate), `UploadEvent`/`UploadResult` (progress/error/cancel modeli), `FirmwareArtifact`, `UploaderRegistry` (board/protocol matching → Supported / UnsupportedProtocol / NoUploaderForProtocol + typed error), `SlipCodec` (ESP SLIP framing, pure), `ReferenceUploader` (transport chunk-streaming reference, protocol-neutral). UI contract'dan foydalanadi — konkret flashing kutubxonasiga bog'liq emas. Testlangan: SlipCodec, protocol resolution, registry matching, ReferenceUploader (monotonic progress, write-failure→Failed, empty/invalid→Failure). **MI-124/125:** real ESP/AVR bootloader state machine + hardware (MI-155) |
| MI-124 | ESP32-S3 upload PoC | PARTIAL | `feature/usb/upload/EspSerialUploader`: haqiqiy Espressif SLIP bootloader state machine (`sync→flash_begin→flash_write*→flash_end(reboot)`, XOR-checksum, status tekshiruvi, sync retry+timeout), MI-123 `FirmwareUploader` contract ustida. `SlipCodec`ga `encodeRaw/decodeRaw` qo'shildi (esptool `read` framing). `FakeEspDevice` test-transporti bootloader'ni emulyatsiya qiladi → to'liq flow + xato yo'llari (fail-sync, write-status error, empty) testlandi (5 test). **Qolgan:** real ESP32-S3 board'da byte-exact wire tasdig'i + failure recovery + telefon/kabel matritsasi (MI-155) |
| MI-125 | Arduino Uno upload PoC | PARTIAL | `feature/usb/upload/Stk500Uploader`: ATmega16U2 bootloader STK500 v1 state machine (`get_sync → load_address→load_page→page_erase→page_write (per page) → leave_boot`), word-addressing, CRC16-CCITT page checksum, status tekshiruvi, sync retry+timeout — MI-123 `FirmwareUploader` contract ustida. `FakeArduinoBootloader` test-transporti protokolni emulyatsiya qiladi (page CRC valid, fail-sync, page-status error). Testlangan (5): to'liq paging (300B→3 sahifa), sync-fail, page-status-fail, empty, supports. **Qolgan:** real Uno'da byte-exact CRC/timing/DTR bootloader-entry + telefon/kabel matritsasi (MI-155) |

## Oxirgi tekshiruv natijalari (2026-12-13, Windows 11)

| Buyruq | Natija |
|---|---|
| `mobile: ./gradlew :core:common:testAndroidHostTest :shared:testAndroidHostTest :feature:editor:testAndroidHostTest :androidApp:assembleDebug :androidApp:assembleBenchmark` | BUILD SUCCESSFUL, 46/46 test, debug + benchmark APK |
| Emulyator (API 36, x86_64): Editor Lab qo'lda + `EditorBenchmarkActivity` | Ishladi; raqamlar — [benchmarks/MI-030-editor.md](benchmarks/MI-030-editor.md) |
| `backend: ./gradlew test` | BUILD SUCCESSFUL, 11/11 test (`-Xlint:all -Werror`) |

iOS target'lar Windows'da kompilyatsiya qilinmaydi — tekshirilmagan.

## Oxirgi tekshiruv natijalari (2026-12-14, macOS / JDK 25 / Gradle 9.7.0 / SDK android-37.0)

| Buyruq | Natija |
|---|---|
| `mobile: ./gradlew :core:common:testAndroidHostTest :core:db:testAndroidHostTest :shared:testAndroidHostTest :feature:editor:testAndroidHostTest :feature:usb:testAndroidHostTest :androidApp:assembleDebug` | BUILD SUCCESSFUL, **130/130 test** (core/common 21, core/db 7, shared 11, editor 22, usb 69), debug APK |
| `backend: ./gradlew test` (Docker RUNNING) | BUILD SUCCESSFUL, **13/13 test** — ApiFoundation 8 + CorrelationIds 3 + **DatabaseMigration 2** (real PostgreSQL 17 container, `-Xlint:all -Werror`) |

MI-120 sof logikasi (katalog, board geyristikasi, reducer, permission-denied + detach fake-transport) unit-testlangan. MI-121 sof qatlami (settings, line-ending, framer, byte formatter, driver planner, EchoLoopback two-way + clean close) unit-testlangan. MI-122 monitor qatlami (SerialLogBuffer backpressure/pause/export/timestamp, SerialMonitor two-way echo + pause-drop + clear + disconnect status) unit-testlangan. MI-012 DI/navigation (`NavigatorTest`, `AppGraphTest`) unit-testlangan. MI-014 SQLDelight `core/db` CRUD + migration + preferences real JVM SQLite host-test'da o'tdi. Real USB serial board'da attach/permission/detach va jonli bulk/control almashinuvi bu muhitda USB Host bo'lmagani uchun bajarilmadi — MI-155 hardware bosqichiga qoldirildi.

## Keyingi qadamlar (TASK_BACKLOG §15 tartibida)

1. **MI-031** — editor integration (Sora, MI-022 ga ham bog'liq): avval real qurilmada benchmark + IME tekshiruvi.
2. **MI-020/021** — `SPEC-PROJ-001` APPROVED bo'lgach (hozir DRAFT; PROJ-OQ-001 blocker): MI-014 lokal DB + MI-101 backend Postgres tayyor.
3. **MI-118** — mobile build workflow (build screen → MI-114 API → artifact download → MI-123/124/125 uploader registry).
4. **MI-104** — Object storage adapter (S3 abstraksiyasi; Testcontainers/MinIO pattern MI-101 bilan tayyor).
