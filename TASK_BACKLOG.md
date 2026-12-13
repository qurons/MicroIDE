# MicroIDE --- Development Task Backlog

**Versiya:** 1.0\
**Sana:** 2026-12-13\
**Maqsad:** Ishlarni boshqa AI coding modellari bilan ketma-ket bajarish
uchun Epic → Task → Acceptance Criteria formatida berish.

------------------------------------------------------------------------

## 0. Ishlash qoidalari

### 0.1 Task bajarish tartibi

Har bir task uchun: 1. Tegishli `PROJECT_PLAN.md` va `TAD.md`
bo'limlarini o'qish. 2. Repository'dagi amaldagi kodni tekshirish. 3.
Avval qisqa implementation plan taqdim etish. 4. Faqat task scope ichida
kod yozish. 5. Unit/integration test qo'shish. 6. Build/test
komandalarini ishga tushirish. 7. O'zgargan fayllar va natijani hisobot
qilish. 8. Keyingi task'ga o'tishdan oldin review qilish.

### 0.2 AI coding model uchun umumiy prompt

``` text
You are implementing one scoped task in the MicroIDE project.

Read PROJECT_PLAN.md, TAD.md, and the task description before coding.
Inspect the existing repository and follow its established conventions.
Do not invent dependency versions or APIs. Verify compatibility against
official documentation and the project's version catalog.
Do not refactor unrelated modules.
First provide a short implementation plan and list assumptions.
Then implement the task, add/update tests, run relevant checks, and report:
- files changed
- design decisions
- commands executed
- test/build results
- known limitations
- follow-up risks

Do not claim tests passed unless you actually ran them.
Do not add secrets or credentials.
```

### 0.3 Priority

-   **P0:** MVP uchun bloklovchi.
-   **P1:** Professional beta uchun muhim.
-   **P2:** Keyingi release.
-   **P3:** Future/optional.

### 0.4 Status

Boshlanishida barcha task'lar `TODO`. Task'ni `DONE` qilish uchun
acceptance criteria va testlar bajarilishi shart.

------------------------------------------------------------------------

# EPIC 00 --- Product & Architecture Foundation

## MI-001 --- Repository va hujjatlar baseline'i

**Priority:** P0\
**Depends on:** ---

Vazifalar: - Monorepo yaratish. - `PROJECT_PLAN.md`, `TAD.md`,
`TASK_BACKLOG.md` hujjatlarini qo'shish. - Branch naming va commit
convention belgilash. - Pull request template yaratish. -
`.editorconfig` va `.gitignore` qo'shish.

Acceptance criteria: - Repository mobile/backend/worker/docs/infra
kataloglariga ega. - Hujjatlar repository ichida mavjud. - Secret va
build artifact'lar Git'ga kirmaydi.

## MI-002 --- Architecture Decision Records

**Priority:** P0\
**Depends on:** MI-001

ADR'lar: - Android-first. - KMP + Compose Multiplatform. - Modular
monolith. - Hybrid build. - Build worker isolation. - Editor
selection. - Database/storage selection.

Acceptance criteria: - Har bir qaror context, alternatives, decision va
consequences bilan yozilgan. - Ochiq masalalar alohida ro'yxatlangan.

## MI-003 --- Dependency va version policy

**Priority:** P0\
**Depends on:** MI-001

Vazifalar: - Kotlin/Compose/Gradle version catalog. - Backend dependency
management. - Version pinning qoidalari. - Dependency update policy.

Acceptance criteria: - Dependency version'lari markazlashgan. - Dynamic
`+`, `LATEST`, `RELEASE` versiyalari yo'q. - Build reproducible.

------------------------------------------------------------------------

# EPIC 01 --- KMP Mobile Foundation

## MI-010 --- KMP starter project

**Priority:** P0\
**Depends on:** MI-001, MI-003

Vazifalar: - Android target. - iOS target skeleton. - Compose
Multiplatform setup. - Gradle convention va source set'lar.

Acceptance criteria: - Android app build bo'ladi. - iOS project skeleton
Xcode'da ochiladi. - Shared module test ishlaydi. - README'da build
komandalar bor.

## MI-011 --- Core result/error/logging

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - Shared result/error model. - Structured logging
abstraction. - Correlation/request ID model. - Platform logger
implementation.

Acceptance criteria: - Domain qatlam platform logger'ga bevosita bog'liq
emas. - Error mapping testlangan.

## MI-012 --- Dependency injection va navigation

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - DI framework PoC va tanlovi. - Feature navigation. - App
startup graph.

Acceptance criteria: - Screen'lar DI orqali kerakli use case oladi. -
Navigation unit/UI test bilan tekshiriladi.

## MI-013 --- Design system

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - Color, typography, spacing, shape tokens. - Buttons, text
fields, cards, dialogs. - Light/dark theme. - Loading/error/empty
components.

Acceptance criteria: - Asosiy UI komponentlari yagona design system'dan
foydalanadi. - Accessibility label va contrast tekshiriladi.

## MI-014 --- Local database va preferences PoC

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - SQLDelight va Room KMP'ni PoC bilan taqqoslash. - Migration
strategy. - Preferences abstraction. - Tanlangan yechimni ADR'da qayd
etish.

Acceptance criteria: - Android CRUD test o'tadi. - iOS compatibility
qarori hujjatlashtiriladi. - Schema migration test mavjud.

------------------------------------------------------------------------

# EPIC 02 --- Project Management

## MI-020 --- Project domain model

**Priority:** P0\
**Depends on:** MI-011

Vazifalar: - Project, ProjectFile, BuildProfile model. - Repository
interface. - Validation rule.

Acceptance criteria: - Domain model platformaga bog'liq emas. -
Validation unit test bilan qamrab olingan.

## MI-021 --- Local project persistence

**Priority:** P0\
**Depends on:** MI-014, MI-020

Vazifalar: - Project CRUD. - Recent projects. - Project metadata. -
Local project file storage.

Acceptance criteria: - Project app qayta ishga tushganda saqlanadi. -
CRUD testlar o'tadi. - Atomic save strategiyasi mavjud.

## MI-022 --- Project file explorer

**Priority:** P0\
**Depends on:** MI-021, MI-013

Vazifalar: - File tree. - New/rename/delete file. - Folder management. -
File open/save.

Acceptance criteria: - Nested folder ishlaydi. - Invalid path va path
traversal bloklanadi. - File operation error'lari UI'da ko'rsatiladi.

## MI-023 --- Project import/export

**Priority:** P1\
**Depends on:** MI-021

Vazifalar: - ZIP export. - ZIP import. - Manifest validation. - Archive
size/file count limit.

Acceptance criteria: - Export qilingan project qayta import qilinadi. -
ZIP path traversal testlari mavjud. - Noto'g'ri arxiv xavfsiz rad
etiladi.

## MI-024 --- Project templates

**Priority:** P1\
**Depends on:** MI-021

Vazifalar: - Template manifest. - Blink, Serial, ESP32 starter. -
Template board compatibility.

Acceptance criteria: - Template'dan yangi project yaratiladi. - Template
source va metadata testlangan.

------------------------------------------------------------------------

# EPIC 03 --- Code Editor

## MI-030 --- Editor technology evaluation

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - Kamida 2--3 editor yechimini taqqoslash. - KMP/Compose
integration PoC. - C/C++ syntax highlighting. - Large file benchmark. -
License review.

Acceptance criteria: - Tanlov ADR bilan tasdiqlangan. - Android PoC
ishlaydi. - iOS support holati va cheklovlari qayd etilgan.

## MI-031 --- Editor integration

**Priority:** P0\
**Depends on:** MI-030, MI-022

Vazifalar: - Editor adapter. - File-to-editor binding. - Save/dirty
state. - Editor lifecycle.

Acceptance criteria: - Project file ochiladi va tahrirlanadi. - Save'dan
keyin matn yo'qolmaydi. - Screen rotate/recreate holati tekshiriladi.

## MI-032 --- Editor essentials

**Priority:** P0\
**Depends on:** MI-031

Vazifalar: - Line numbers. - Syntax highlighting. - Auto-indent. -
Find/replace. - Undo/redo. - Bracket matching. - Tabs.

Acceptance criteria: - C/C++ fayllar uchun asosiy editor funksiyalari
ishlaydi. - Keyboard/IME bilan test qilingan.

## MI-033 --- Editor advanced features

**Priority:** P1\
**Depends on:** MI-032

Vazifalar: - Code folding. - Snippets. - Code completion PoC. -
Diagnostics display. - Symbol navigation feasibility.

Acceptance criteria: - Completion/diagnostics provider abstraction
mavjud. - Performance regressiyasi yo'q.

------------------------------------------------------------------------

# EPIC 04 --- Board & Platform Catalog

## MI-040 --- Board catalog domain

**Priority:** P0\
**Depends on:** MI-020

Vazifalar: - BoardDefinition. - PlatformPackage. - Board options
schema. - Supported upload protocol metadata.

Acceptance criteria: - Board metadata versioned. - Invalid board
configuration rad etiladi.

## MI-041 --- Backend board catalog API

**Priority:** P0\
**Depends on:** MI-100, MI-040

Vazifalar: - Board list/detail endpoint. - Search/filter. - Package
version endpoint. - Seed data.

Acceptance criteria: - OpenAPI contract mavjud. - Pagination va
validation testlangan.

## MI-042 --- Mobile board browser

**Priority:** P0\
**Depends on:** MI-040, MI-041

Vazifalar: - Board list UI. - Search. - Board detail. - Project board
selection.

Acceptance criteria: - Board tanlovi project manifest'da saqlanadi. -
Offline cached catalog fallback bor.

## MI-043 --- Board package manager

**Priority:** P1\
**Depends on:** MI-040

Vazifalar: - Package metadata. - Download/install state. - Version
pinning. - Checksum validation.

Acceptance criteria: - Package install progress ko'rsatiladi. - Checksum
mismatch rad etiladi. - Package version project'da pin qilinadi.

------------------------------------------------------------------------

# EPIC 05 --- Backend Foundation

## MI-100 --- Spring Boot service skeleton

**Priority:** P0\
**Depends on:** MI-001, MI-003

Vazifalar: - Java LTS va Spring Boot compatibility tasdiqlash. - Spring
Boot application. - Modular package structure. - Profiles:
local/test/staging/prod. - Configuration management.

Acceptance criteria: - Application ishga tushadi. - Health endpoint
mavjud. - Secrets source control'da yo'q.

## MI-101 --- PostgreSQL integration

**Priority:** P0\
**Depends on:** MI-100

Vazifalar: - PostgreSQL. - Flyway yoki Liquibase tanlash. - Baseline
migration. - Testcontainers.

Acceptance criteria: - Fresh DB migration ishlaydi. - Integration test
real PostgreSQL container'da o'tadi. - Migration policy
hujjatlashtirilgan.

## MI-102 --- API standards va OpenAPI

**Priority:** P0\
**Depends on:** MI-100

Vazifalar: - `/api/v1`. - Error response standard. - Validation. -
Pagination. - Correlation ID. - OpenAPI generation.

Acceptance criteria: - API contract hujjati avtomatik yoki pipeline'da
yangilanadi. - Invalid request testlangan.

## MI-103 --- Authentication & authorization

**Priority:** P1\
**Depends on:** MI-101, MI-102

Vazifalar: - OIDC yoki secure auth strategy PoC. - Access/refresh token
lifecycle. - User ownership checks. - Role model.

Acceptance criteria: - Unauthorized request rad etiladi. - User boshqa
user project'ini o'qiy olmaydi. - Refresh token revoke/rotation
testlangan.

## MI-104 --- Object storage adapter

**Priority:** P0\
**Depends on:** MI-100

Vazifalar: - S3-compatible storage abstraction. - Upload/download. -
Presigned URL. - Checksum. - Retention policy.

Acceptance criteria: - Private object storage ishlaydi. - Unauthorized
user artifact ololmaydi. - Checksum tekshiriladi.

## MI-105 --- Redis/cache decision

**Priority:** P2\
**Depends on:** MI-100

Vazifalar: - Redis kerakligini workload bilan asoslash. - Cache/rate
limit PoC. - ADR.

Acceptance criteria: - Redis faqat aniq use case bilan qo'shiladi. -
Redis ishlamasa core project data yo'qolmaydi.

------------------------------------------------------------------------

# EPIC 06 --- Cloud Build Pipeline

## MI-110 --- Build domain and state machine

**Priority:** P0\
**Depends on:** MI-100

Vazifalar: - BuildJob model. - State transition validation. -
Idempotency. - Retry/cancel semantics.

Acceptance criteria: - Noto'g'ri status transition rad etiladi. -
Duplicate request duplicate build yaratmaydi.

## MI-111 --- Arduino CLI worker PoC

**Priority:** P0\
**Depends on:** MI-110

Vazifalar: - Worker image. - Arduino CLI install. - Minimal sample
compile. - Toolchain version pin.

Acceptance criteria: - Worker ichida sample firmware build bo'ladi. -
Build log va artifact olinadi. - Image tag immutable.

## MI-112 --- Build worker isolation

**Priority:** P0\
**Depends on:** MI-111

Vazifalar: - Non-root. - Resource limits. - Ephemeral workspace. -
Network egress restriction. - Timeout. - Cleanup.

Acceptance criteria: - Build container host secrets/filesystem'ga kira
olmaydi. - Limit oshganda job to'xtaydi. - Workspace job tugagach
tozalanadi.

## MI-113 --- Job queue/orchestrator

**Priority:** P0\
**Depends on:** MI-110, MI-112

Vazifalar: - Atomic claim. - Lease/heartbeat. - Retry. -
Dead-letter/failed state. - Cancellation. - Worker health.

Acceptance criteria: - Ikki worker bitta job'ni parallel claim
qilmaydi. - Worker crash bo'lsa lease expiry orqali recovery mavjud.

## MI-114 --- Build API

**Priority:** P0\
**Depends on:** MI-110, MI-104, MI-113

Vazifalar: - Create build. - Get status. - Cancel build. - Get
logs/events. - Get artifact metadata.

Acceptance criteria: - OpenAPI contract. - Ownership check. -
Idempotency. - API integration tests.

## MI-115 --- Build log streaming

**Priority:** P1\
**Depends on:** MI-114

Vazifalar: - SSE endpoint. - Sequence ID. - Reconnect/replay. - Log
retention.

Acceptance criteria: - Client uzilib qayta ulanganda log davom
ettiriladi. - Duplicate event client'da aniqlanadi.

## MI-116 --- Arduino Uno cloud build

**Priority:** P0\
**Depends on:** MI-111, MI-114

Vazifalar: - Board package install/cache. - Uno FQBN. - Compile. -
Artifact metadata.

Acceptance criteria: - Known sample successful build. - Failure
diagnostics saqlanadi.

## MI-117 --- ESP32-S3 cloud build

**Priority:** P0\
**Depends on:** MI-116

Vazifalar: - ESP32 Arduino core pin. - ESP32-S3 board profile. -
Toolchain cache. - Build options.

Acceptance criteria: - ESP32-S3 sample build. - Core/toolchain version
metadata artifact bilan saqlanadi.

## MI-118 --- Mobile build workflow

**Priority:** P0\
**Depends on:** MI-114, MI-115, MI-042

Vazifalar: - Build screen. - Build mode selection. - Build request. -
Status/log display. - Artifact download.

Acceptance criteria: - Project → Build → Result workflow ishlaydi. -
Loading, failed, offline va cancelled state'lar mavjud.

------------------------------------------------------------------------

# EPIC 07 --- Android USB & Serial

## MI-120 --- USB Host discovery PoC

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - USB device enumeration. - VID/PID/interface read. -
Permission flow. - Detach handling.

Acceptance criteria: - Test Android telefonida USB serial board
aniqlanadi. - Permission denied va unplug holatlari to'g'ri
boshqariladi.

## MI-121 --- USB serial transport adapter

**Priority:** P0\
**Depends on:** MI-120

Vazifalar: - Serial library evaluation. - Connect/disconnect. -
Read/write byte stream. - Baud/parity/data bits/stop bits. - Driver
compatibility tests.

Acceptance criteria: - ESP32-S3 serial port bilan ikki tomonlama data
exchange. - Disconnect'da stream to'g'ri yakunlanadi.

## MI-122 --- Serial Monitor UI

**Priority:** P0\
**Depends on:** MI-121

Vazifalar: - Live RX. - TX input. - Baud rate. - ASCII/HEX. -
Timestamp. - Pause/clear/export.

Acceptance criteria: - Uzluksiz log'da UI qotib qolmaydi. - Log buffer
limit va backpressure bor. - USB uzilganda aniq status ko'rsatiladi.

## MI-123 --- Firmware uploader abstraction

**Priority:** P0\
**Depends on:** MI-121, MI-118

Vazifalar: - FirmwareUploader contract. - Upload options. -
Progress/error model. - Board/protocol matching.

Acceptance criteria: - UI konkret flashing library'ga bog'liq emas. -
Unsupported protocol aniq ko'rsatiladi.

## MI-124 --- ESP32-S3 upload PoC

**Priority:** P0\
**Depends on:** MI-123, MI-117

Vazifalar: - ESP flashing tool/library evaluation. - Bootloader
handshake. - Flash write/verify. - Reset/reconnect. - Real hardware
tests.

Acceptance criteria: - Tanlangan test board'da firmware upload takroran
muvaffaqiyatli. - Upload failure recovery hujjatlashtirilgan. -
Telefon/kabel/board compatibility qayd etilgan.

## MI-125 --- Arduino Uno upload PoC

**Priority:** P1\
**Depends on:** MI-123

Vazifalar: - Bootloader protocol. - Serial adapter. - Upload progress. -
Verification.

Acceptance criteria: - Qo'llab-quvvatlanadigan Uno board'da upload
testlangan.

------------------------------------------------------------------------

# EPIC 08 --- Library Management

## MI-130 --- Library catalog integration

**Priority:** P1\
**Depends on:** MI-100

Vazifalar: - Trusted library source. - Search/detail/version. - Metadata
normalization. - License fields.

Acceptance criteria: - Library result'larda version va source
ko'rsatiladi. - Untrusted source flag mavjud.

## MI-131 --- Dependency resolver

**Priority:** P1\
**Depends on:** MI-130, MI-020

Vazifalar: - Version constraints. - Dependency graph. - Conflict
detection. - Lockfile generation.

Acceptance criteria: - Bir xil lockfile bir xil dependency set'ni
beradi. - Version conflict tushunarli ko'rsatiladi.

## MI-132 --- Mobile Library Manager

**Priority:** P1\
**Depends on:** MI-131

Vazifalar: - Search UI. - Install/remove. - Project dependency view. -
Cache.

Acceptance criteria: - Project'ga library qo'shiladi. - Build request
dependency lock'ni yuboradi.

------------------------------------------------------------------------

# EPIC 09 --- Cloud Projects & Sync

## MI-140 --- Project backend CRUD

**Priority:** P1\
**Depends on:** MI-103, MI-104

Vazifalar: - Project metadata API. - Ownership. - Version snapshots. -
Source object upload/download.

Acceptance criteria: - User faqat o'z project'iga kira oladi. - Source
checksum tekshiriladi.

## MI-141 --- Mobile project sync

**Priority:** P1\
**Depends on:** MI-140, MI-021

Vazifalar: - Upload/download. - Sync state. - Retry. - Conflict
detection.

Acceptance criteria: - Conflict avtomatik overwrite qilinmaydi. - User
local/server version'ni tanlay oladi.

## MI-142 --- Version history

**Priority:** P2\
**Depends on:** MI-140

Vazifalar: - Version list. - Restore as copy. - Snapshot metadata.

Acceptance criteria: - Eski versiya yangi project copy sifatida
tiklanadi. - Audit event yoziladi.

------------------------------------------------------------------------

# EPIC 10 --- Security, Observability & Release

## MI-150 --- Mobile security baseline

**Priority:** P0\
**Depends on:** MI-010

Vazifalar: - Secure token storage. - HTTPS. - ZIP validation. -
Sensitive logging review. - MASVS checklist.

Acceptance criteria: - Token plain preferences'da saqlanmaydi. - Import
path traversal testlari o'tadi. - Privacy checklist mavjud.

## MI-151 --- Backend security baseline

**Priority:** P0\
**Depends on:** MI-100, MI-103

Vazifalar: - Rate limiting. - Input validation. - Authorization tests. -
Secrets management. - Audit logging.

Acceptance criteria: - Access control integration tests o'tadi. -
Secrets repository'da yo'q.

## MI-152 --- Worker security review

**Priority:** P0\
**Depends on:** MI-112

Vazifalar: - Threat model. - Container scan. - Egress test. - Resource
exhaustion test. - Artifact validation.

Acceptance criteria: - Security review report mavjud. - Critical/high
finding'lar release'dan oldin yopilgan.

## MI-153 --- Observability

**Priority:** P1\
**Depends on:** MI-100, MI-113

Vazifalar: - Structured logs. - Metrics. - Trace propagation. -
Dashboard. - Alert rules.

Acceptance criteria: - API request'dan worker build'gacha correlation
mavjud. - Queue depth va build duration kuzatiladi.

## MI-154 --- CI/CD pipeline

**Priority:** P0\
**Depends on:** MI-001, MI-010, MI-100

Vazifalar: - Mobile checks. - Backend tests. - Worker image
build/scan. - Staging deployment. - Release approval.

Acceptance criteria: - Pull request'da test va lint avtomatik
ishlaydi. - Production deploy approval bilan. - Secret'lar CI secret
store'da.

## MI-155 --- Hardware compatibility test matrix

**Priority:** P0\
**Depends on:** MI-120, MI-124

Vazifalar: - Android phone matrix. - USB cable/OTG matrix. - Board
revision matrix. - Upload/serial regression checklist.

Acceptance criteria: - Qo'llab-quvvatlanadigan kombinatsiyalar
hujjatlashtirilgan. - Marketing'da faqat testdan o'tgan board/device'lar
ko'rsatiladi.

------------------------------------------------------------------------

# EPIC 11 --- Professional Beta & iOS

## MI-160 --- Performance profiling

**Priority:** P1\
**Depends on:** MI-032, MI-118

Acceptance criteria: - Editor typing/scroll benchmark. - Memory
profiling. - Large log buffer test. - Performance regression baseline.

## MI-161 --- Accessibility & responsive UI

**Priority:** P1\
**Depends on:** MI-013

Acceptance criteria: - Screen reader labels. - Scalable text. -
Tablet/landscape layouts. - Touch target review.

## MI-162 --- iOS shared app feasibility

**Priority:** P2\
**Depends on:** MI-010, MI-031

Vazifalar: - iOS project build. - Shared project/editor logic. - File
handling. - Cloud build workflow. - Keychain. - BLE feasibility review.

Acceptance criteria: - iOS app skeleton build bo'ladi. - Platform
limitations hujjatlashtiriladi. - USB upload mavjud deb e'lon
qilinmaydi, toki real qurilmada tasdiqlanmaguncha.

## MI-163 --- AI assistant integration

**Priority:** P3\
**Depends on:** MI-032, MI-118, MI-150

Vazifalar: - Provider abstraction. - User consent. - Code context
minimization. - Explain error / explain code. - AI output review UX.

Acceptance criteria: - Source code user roziligisiz tashqi AI
provider'ga yuborilmaydi. - AI takliflari avtomatik upload qilinmaydi. -
Provider key backend secret store'da.

------------------------------------------------------------------------

# 12. Tavsiya etilgan bajarish ketma-ketligi

Parallel ishlash mumkin bo'lgan yo'nalishlar: - Mobile foundation. -
Backend foundation. - Editor PoC. - USB PoC. - Build worker PoC.

Ammo integratsiya contract'lari erta kelishilsin.

  -----------------------------------------------------------------------
  Sprint                  Asosiy vazifalar        Natija
  ----------------------- ----------------------- -----------------------
  Sprint 0                MI-001--003, PoC        Repository va qarorlar
                          rejalari                

  Sprint 1                MI-010--014,            Mobile/backend skeleton
                          MI-100--102             

  Sprint 2                MI-020--024,            Project va editor alpha
                          MI-030--031             

  Sprint 3                MI-040--042,            Board catalog va build
                          MI-110--114             backend

  Sprint 4                MI-116--118,            Cloud build + serial
                          MI-120--122             monitor

  Sprint 5                MI-117, MI-123--124,    ESP32-S3 upload va
                          MI-150--155             security

  Sprint 6                MI-130--132,            Libraries va cloud sync
                          MI-140--141             

  Sprint 7                MI-033, MI-153,         Professional beta
                          MI-160--161             hardening

  Later                   MI-142, MI-162--163     Version history, iOS,
                                                  AI
  -----------------------------------------------------------------------

Sprint davomiyligi jamoa hajmi va PoC natijalariga qarab belgilanadi; bu
jadval qat'iy deadline emas.

------------------------------------------------------------------------

# 13. Release gates

## Internal Alpha

-   Project create/open/save.
-   Editor basic functions.
-   Board select.
-   Cloud build sample.
-   Build logs.
-   No critical crash.

## Hardware Alpha

-   USB discovery.
-   Serial Monitor.
-   ESP32-S3 upload on documented test setup.
-   Upload error handling.
-   Compatibility matrix.

## Closed Beta

-   Account.
-   Cloud project.
-   Library manager basic.
-   Security review.
-   Telemetry/privacy controls.
-   Support/feedback channel.

## Public Release

-   Regression suite.
-   Performance baseline.
-   Backup/restore drill.
-   Worker sandbox review.
-   Privacy policy and terms.
-   Store listing claims match tested capabilities.
-   Release rollback plan.

------------------------------------------------------------------------

# 14. AI task execution checklist

Har bir task oldidan:

-   [ ] Task ID va scope aniq.
-   [ ] Dependencies DONE.
-   [ ] Tegishli TAD bo'limi o'qilgan.
-   [ ] Repository conventions ko'rilgan.
-   [ ] API/interface contract tasdiqlangan.

Har bir task yakunida:

-   [ ] Implementation acceptance criteria bajarilgan.
-   [ ] Tests yozilgan va ishga tushirilgan.
-   [ ] Lint/static analysis o'tgan.
-   [ ] Build natijasi tekshirilgan.
-   [ ] Hujjatlar yangilangan.
-   [ ] Security/privacy ta'siri ko'rib chiqilgan.
-   [ ] O'zgargan fayllar ro'yxati berilgan.
-   [ ] Known limitation yozilgan.

------------------------------------------------------------------------

## 15. Birinchi ishga tushirish uchun aniq start

Birinchi navbatda quyidagi 5 ishni bajaring:

1.  **MI-001:** monorepo va hujjatlar.
2.  **MI-002:** ADR'lar.
3.  **MI-010:** KMP starter.
4.  **MI-030:** editor PoC.
5.  **MI-120:** Android USB discovery PoC.

Bular tugamaguncha katta feature'larni parallel yozishga shoshilmang.
Ayniqsa editor va USB tanlovi keyingi arxitekturaga katta ta'sir qiladi.

**MVP yakuniy vertical slice:** project yaratish → kod yozish → board
tanlash → cloud build → firmware artifact olish → Android USB orqali
ESP32-S3'ga upload → Serial Monitor.
