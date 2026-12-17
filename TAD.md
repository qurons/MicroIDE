# MicroIDE --- Technical Architecture Document (TAD)

**Hujjat versiyasi:** 1.1\
**Sana:** 2026-12-17\
**Holat:** Production baseline (Android-first release + iOS shared KMP framework tayyor; split API/Worker deployable)\
**Mahsulot:** Android-first mobil Embedded Development IDE (KMP shared UI/domain iOS bilan bo'lishiladi)

------------------------------------------------------------------------

## 1. Maqsad va qamrov

Ushbu hujjat MicroIDE mobil ilovasi, Spring Boot backend'i va
izolyatsiyalangan build worker infratuzilmasining texnik arxitekturasini
belgilaydi.

MicroIDE foydalanuvchiga mobil qurilmada embedded loyihalar yaratish,
C/C++ kodini tahrirlash, board va library tanlash, build bajarish,
firmware artifact olish, Android'da mos USB qurilmaga firmware yuklash
va Serial Monitor'dan foydalanish imkonini beradi.

### 1.1 Arxitektura maqsadlari

-   Android'da birinchi professional release.
-   KMP orqali business logic va domain qatlamlarini bo'lishish.
-   Compose Multiplatform orqali umumiy UI imkoniyatlarini maksimal
    ishlatish.
-   Spring Boot modular monolith bilan backend murakkabligini
    boshqarish.
-   Cloud build'larni alohida izolyatsiyalangan worker'da bajarish.
-   Local va cloud build'ni bir xil build contract orqali boshqarish.
-   Board/toolchain/library versiyalarini pin qilib, build'ni takrorlash
    imkoniyati.
-   iOS'ni keyingi bosqichda platforma cheklovlarini hisobga olgan holda
    qo'shish.

### 1.2 Arxitektura doirasidan tashqarida

Birinchi release uchun: - To'liq desktop IDE. - Barcha
Arduino-compatible board'larni qo'llash. - iOS'da universal USB firmware
upload. - To'liq circuit simulation. - Real-time collaborative
editing. - Foydalanuvchi kodini backend API process ichida bajarish.

------------------------------------------------------------------------

## 2. Arxitektura qarorlari (ADR baseline)

  -----------------------------------------------------------------------
  ID                      Qaror                   Sabab
  ----------------------- ----------------------- -----------------------
  ADR-001                 Android-first, iOS      USB va toolchain
                          later                   imkoniyatlari
                                                  Android'da qulayroq

  ADR-002                 KMP + Compose           Shared domain/data va
                          Multiplatform           UI

  ADR-003                 Spring Boot modular     Boshlang'ich operatsion
                          monolith                murakkablikni
                                                  kamaytirish

  ADR-004                 Build worker alohida    Untrusted code'ni
                          deployable              API'dan ajratish

  ADR-005                 Hybrid build            Target va qurilma
                                                  imkoniyatiga qarab
                                                  local/cloud

  ADR-006                 PostgreSQL + object     Metadata va katta
                          storage                 source/artifact
                                                  fayllarni ajratish

  ADR-007                 REST + SSE              Build job status/log
                          (boshlang'ich)          eventlarini sodda
                                                  yetkazish

  ADR-008                 Board/toolchain version Reproducible build
                          pinning                 

  ADR-009                 USB platform adapter    Android/iOS hardware
                                                  farqlarini izolyatsiya
                                                  qilish
  -----------------------------------------------------------------------

Har bir qaror implementatsiya oldidan ADR faylida `Context`, `Decision`,
`Alternatives`, `Consequences` bilan tasdiqlansin. Texnologiya
versiyalari `libs.versions.toml` yoki backend dependency management'da
markazlashtirilsin.

------------------------------------------------------------------------

## 3. Tizim konteksti

``` text
                 ┌─────────────────────────┐
                 │       End User          │
                 └────────────┬────────────┘
                              │
                              ▼
                 ┌─────────────────────────┐
                 │    MicroIDE Mobile     │
                 │ KMP + Compose          │
                 │ Projects / Editor      │
                 │ Build / Device / Serial│
                 └───────┬─────────┬───────┘
                         │         │
                  Local  │         │ HTTPS
                  files  │         ▼
                         │  ┌─────────────────────┐
                         │  │ Spring Boot API     │
                         │  │ Auth / Projects     │
                         │  │ Catalog / Builds    │
                         │  │ Artifacts / Quotas  │
                         │  └──────┬───────┬──────┘
                         │         │       │
                         │         ▼       ▼
                         │   PostgreSQL  Object Storage
                         │         │
                         │         ▼
                         │    Build Queue
                         │         │
                         │         ▼
                         │  ┌─────────────────────┐
                         │  │ Isolated Build      │
                         │  │ Worker              │
                         │  │ Arduino CLI         │
                         │  │ Platform toolchains │
                         │  └──────────┬──────────┘
                         │             │
                         │             ▼
                         │        Artifacts
                         │
                         ▼
                 USB / Serial Device
```

### 3.1 Tashqi tizimlar

-   Arduino package index va board package manbalari.
-   Arduino library index yoki tasdiqlangan library registry.
-   Object storage.
-   Email/identity provider (agar keyin tashqi auth ishlatilsa).
-   Telemetry/error tracking platformasi (opt-in va privacy talablari
    bilan).

------------------------------------------------------------------------

## 4. Mobile application architecture

### 4.1 Asosiy qatlamlar

1.  **Presentation:** Compose UI, screen state, ViewModel.
2.  **Domain:** use case, business rule, repository interface.
3.  **Data:** repository implementation, API, database, file storage.
4.  **Platform:** Android USB, permissions, file picker, background
    work; iOS uchun alohida adapterlar.
5.  **Core:** logging, serialization, result/error model, design system.

### 4.2 Tavsiya etilgan modul daraxti

``` text
mobile/
├── androidApp/
├── iosApp/
├── composeApp/
├── core/
│   ├── common/
│   ├── model/
│   ├── result/
│   ├── logging/
│   ├── database/
│   ├── network/
│   ├── datastore/
│   ├── files/
│   ├── design-system/
│   └── testing/
├── feature/
│   ├── onboarding/
│   ├── projects/
│   ├── editor/
│   ├── boards/
│   ├── libraries/
│   ├── build/
│   ├── devices/
│   ├── serial-monitor/
│   └── settings/
├── domain/
│   ├── project/
│   ├── board/
│   ├── library/
│   ├── build/
│   ├── device/
│   └── sync/
└── data/
    ├── project/
    ├── catalog/
    ├── build/
    ├── device/
    └── sync/
```

Bu daraxt boshlang'ich yo'nalish. Gradle modulini faqat mustaqil
ownership, build isolation yoki test foydasi bo'lsa ajrating. Juda ko'p
kichik modul yaratish build vaqtini va maintenance'ni oshirishi mumkin.

### 4.3 KMP source set strategiyasi

**commonMain:** - Domain model. - Use case. - Repository interface. -
API DTO/serialization. - Shared validation. - Shared build orchestration
state. - Project metadata va dependency model. - Shared UI (Compose
Multiplatform tanlangan bo'lsa).

**androidMain:** - Android USB Host API. - USB permission handling. -
Android file access. - Android-specific background execution. - Android
secure storage adapter. - Local compiler PoC bo'lsa, Android
process/toolchain adapter.

**iosMain:** - iOS file access. - Keychain adapter. - iOS
lifecycle/background constraints. - BLE/device adapter faqat real use
case va ruxsatlar tasdiqlanganda.

### 4.4 State management

-   Har bir screen uchun immutable `UiState`.
-   User action'lar `UiAction` yoki aniq callback'lar orqali.
-   ViewModel coroutine scope ichida use case chaqiradi.
-   UI `StateFlow` orqali state kuzatadi.
-   Bir martalik navigation/snackbar eventlar uchun aniq event stream.
-   UI ichida business logic bo'lmasin.

Misol:

``` kotlin
data class BuildUiState(
    val status: BuildStatus = BuildStatus.Idle,
    val selectedBoardId: String? = null,
    val logs: List<BuildLogLine> = emptyList(),
    val artifact: BuildArtifact? = null,
    val error: UiError? = null
)
```

### 4.5 Editor adapter boundary

Editor uchinchi tomon komponenti yoki platforma-specific view bo'lishi
mumkin. Uni feature'lardan bevosita foydalanmang.

``` kotlin
interface CodeEditorController {
    fun setDocument(document: EditorDocument)
    fun replaceText(range: TextRange, text: String)
    fun setDiagnostics(items: List<EditorDiagnostic>)
    fun setTheme(theme: EditorTheme)
    fun currentSelection(): TextRange?
}
```

Bu faqat arxitektura contract namunasi. Haqiqiy API editor PoC
natijasiga qarab aniqlanadi. KMP'da native editor view integratsiyasi
platforma-specific bo'lishi mumkin.

------------------------------------------------------------------------

## 5. Mobile domain model

Asosiy domain entity'lar:

``` text
Project
  id
  name
  description
  rootPath
  selectedBoardId
  framework
  createdAt
  updatedAt
  syncState

ProjectFile
  projectId
  relativePath
  contentHash
  contentType
  modifiedAt

BoardDefinition
  id
  vendor
  name
  architecture
  packageId
  supportedUploadProtocols

BuildProfile
  id
  projectId
  boardId
  packageVersion
  libraryLock
  buildOptions

BuildRequest
  projectSnapshot
  target
  buildMode
  idempotencyKey

BuildResult
  buildId
  status
  logs
  artifact
  metadata

DeviceConnection
  deviceId
  transport
  connectionState
  capabilities
```

Domain model API DTO yoki database entity bilan bir xil bo'lishi shart
emas. Mapping repository/data qatlamida bajarilsin.

------------------------------------------------------------------------

## 6. Local storage va project file system

### 6.1 Saqlash modeli

-   Project metadata: local database.
-   Project source: app-private file storage yoki SAF orqali
    foydalanuvchi tanlagan joy.
-   Build cache: app cache directory.
-   Board/toolchain package cache: versioned package directory.
-   Secrets: Android Keystore / iOS Keychain.

### 6.2 Project manifest

Project root'da MicroIDE manifest saqlansin:

``` json
{
  "schemaVersion": 1,
  "projectId": "uuid",
  "name": "Blink ESP32",
  "framework": "arduino",
  "board": {
    "id": "espressif:esp32:esp32s3",
    "packageVersion": "pinned-version"
  },
  "buildProfiles": [
    {
      "name": "debug",
      "buildMode": "automatic"
    }
  ],
  "libraries": []
}
```

Yuqoridagi board ID va version illustrative; haqiqiy catalog'dan
olinadi. Manifest schema version bilan migratsiya qilinadi.

### 6.3 File safety

-   ZIP import'da `../` path traversal'ni bloklash.
-   Symlink va maxsus file type'larni rad etish yoki xavfsiz ishlash.
-   Maksimal arxiv hajmi va file count limit.
-   File encoding aniqlash; UTF-8 default.
-   Atomic save yoki temp-file + rename.
-   Conflict bo'lsa user'ga aniq tanlov ko'rsatish.

------------------------------------------------------------------------

## 7. Editor architecture

### 7.1 Functional requirements

-   C/C++ syntax highlighting.
-   Line number, indent, bracket matching.
-   Search/replace.
-   Multiple tabs.
-   File navigation.
-   Diagnostics.
-   Code completion.
-   Large file handling.
-   Theme/font preferences.

### 7.2 Component selection criteria

Editor PoC'da quyidagilar o'lchansin: - Android va iOS support. -
KMP/Compose integratsiyasi. - 10k/50k/100k qatorli faylda scroll/edit
performance. - Syntax grammar va custom language support. - LSP yoki
language server bilan integratsiya. - Accessibility. - License va
redistribution terms. - Memory footprint. - IME/keyboard va hardware
keyboard tajribasi.

### 7.3 LSP strategiyasi

LSP'ni MVP'da majburiy qilmang. Avval syntax highlighting va compiler
diagnostics. Keyingi bosqichda clangd yoki mos language server'ni
platforma va binary compatibility tekshirilgach qo'shish mumkin. LSP
process'ni ishga tushirish Android/iOS'da alohida engineering task
hisoblanadi.

------------------------------------------------------------------------

## 8. Build architecture

### 8.1 Build contract

Local va cloud build bir xil logical contract qabul qilishi kerak:

``` text
BuildInput
  sourceSnapshot
  boardId
  platformPackageVersion
  framework
  frameworkVersion
  libraryLock
  buildOptions
  buildMode

BuildOutput
  status
  compilerLogs
  diagnostics
  firmwareArtifact
  artifactChecksum
  buildMetadata
```

### 8.2 Build orchestration

``` text
User taps Build
      |
      v
Validate project + board
      |
      v
Resolve capabilities
      |
      +---- Local supported and selected?
      |             |
      |             v
      |       Local Build Adapter
      |
      +---- Cloud selected/required?
                    |
                    v
             Spring Boot Build API
                    |
                    v
               Queue Job
                    |
                    v
           Isolated Build Worker
                    |
                    v
        Artifact + Logs + Metadata
                    |
                    v
              Mobile UI
```

### 8.3 Arduino CLI worker flow

1.  Worker job claim qiladi.
2.  Source snapshot'ni ephemeral workspace'ga oladi.
3.  Manifest va build request'ni validate qiladi.
4.  Pinned core/platform package mavjudligini tekshiradi.
5.  Dependency lock bo'yicha library'larni tayyorlaydi.
6.  Arduino CLI compile command bajaradi.
7.  Log va diagnostics'ni parse qiladi.
8.  Artifact'ni checksum bilan object storage'ga joylaydi.
9.  Build status'ni yakunlaydi.
10. Workspace'ni tozalaydi.

### 8.4 ESP32-S3

-   ESP32 Arduino core version pin qilinadi.
-   Board FQBN va board options catalog orqali resolve qilinadi.
-   Worker image'da toolchain version'lar pin qilinadi.
-   Firmware artifact format va metadata qayd etiladi.
-   USB upload uchun Android adapter esptool workflow'iga mos kelishi
    kerak.
-   Build va upload alohida operatsiyalar: cloud build artifact
    yaratadi; telefon USB orqali artifact'ni qurilmaga uzatadi.

### 8.5 Build log event modeli

``` json
{
  "sequence": 12,
  "timestamp": "2026-12-13T10:15:30Z",
  "level": "INFO",
  "stage": "COMPILING",
  "message": "Compiling sketch",
  "sourceLocation": null
}
```

Log sequence monotonik bo'lsin. Client uzilib qayta ulanganda
`afterSequence` orqali davom ettirsin.

------------------------------------------------------------------------

## 9. Cloud build worker architecture

### 9.1 Komponentlar

-   Build API/orchestrator.
-   Job queue.
-   Worker manager.
-   Ephemeral build container.
-   Toolchain image registry.
-   Artifact object storage.
-   Log/event storage.
-   Cleanup process.

### 9.2 Worker lifecycle

`CREATED → CLAIMED → PREPARING → RUNNING → UPLOADING_ARTIFACT → COMPLETED`

Terminal status'lar: `SUCCEEDED`, `FAILED`, `CANCELLED`, `TIMED_OUT`,
`REJECTED`.

### 9.3 Isolation requirements

-   Har bir job alohida ephemeral container/workspace.
-   Non-root user.
-   Read-only base image.
-   CPU, memory, PID, disk va wall-clock limit.
-   Network egress default deny.
-   Build input'ni tekshirish.
-   Host filesystem va Docker socket'ga access bermaslik.
-   Secret'larni build job'ga uzatmaslik.
-   Artifact allowlist va size limit.
-   Container image immutable tag/digest bilan pin.
-   Worker tugagach workspace cleanup.

Container isolation yagona himoya qatlami emas. Xavf modeliga qarab
gVisor, Kata Containers yoki alohida VM worker'larni baholash kerak.

------------------------------------------------------------------------

## 10. Device & USB architecture

### 10.1 Abstraction

``` kotlin
interface DeviceTransport {
    suspend fun discover(): List<DeviceDescriptor>
    suspend fun connect(deviceId: String): DeviceConnectionResult
    suspend fun disconnect()
    fun incomingBytes(): Flow<ByteArray>
    suspend fun write(bytes: ByteArray)
}

interface FirmwareUploader {
    suspend fun upload(
        connection: DeviceTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions
    ): UploadResult
}
```

Bu pseudocode contract; platforma va transportga mos real API'lar keyin
belgilanadi.

### 10.2 Android USB

-   USB Host API.
-   Device enumeration.
-   VID/PID va interface descriptor tahlili.
-   Permission request.
-   USB serial driver compatibility.
-   Bulk/control transfer.
-   Connection lifecycle.
-   Detach event.
-   Error recovery.

### 10.3 Upload protocol adapter

Har bir protocol o'z adapteriga ega bo'lsin: - Arduino bootloader
adapter. - ESP serial flashing adapter. - Future vendor-specific
adapter.

Upload flow: 1. Device identify. 2. Board profile match. 3. User
confirmation. 4. Bootloader mode entry (faqat mos protocol'da). 5. Flash
erase/write/verify. 6. Progress events. 7. Reset/reconnect. 8. Result va
log.

### 10.4 Serial Monitor

-   RX stream.
-   TX command.
-   Baud rate.
-   Data bits/parity/stop bits.
-   Line ending.
-   ASCII/HEX.
-   Timestamp.
-   Pause/resume.
-   Export.
-   Session lifecycle.

USB serial driver va upload library tanlovi alohida PoC'dan o'tsin.
Android API barcha USB-serial chipsetlarni avtomatik
qo'llab-quvvatlamaydi.

------------------------------------------------------------------------

## 11. Backend architecture

### 11.1 Modular monolith

``` text
backend/
├── app/
└── modules/
    ├── identity/
    ├── user/
    ├── project/
    ├── catalog/
    ├── library/
    ├── build/
    ├── artifact/
    ├── quota/
    └── audit/
```

Har bir modul ichida:

``` text
module-name/
  api/
  application/
  domain/
  infrastructure/
```

Modullar bir-birining repository yoki database entity'lariga bevosita
bog'lanmasin. Modullararo interaction application service yoki internal
event orqali bo'lsin.

### 11.2 Backend stack

-   Java 21 LTS.
-   Spring Boot 4.x, barcha kerakli dependency compatibility
    tasdiqlangandan keyin.
-   Spring Security.
-   Spring Data JPA.
-   PostgreSQL.
-   Flyway yoki Liquibase --- bittasini tanlash.
-   Redis --- cache/rate limit/job coordination ehtiyojiga qarab.
-   S3-compatible object storage.
-   Spring Actuator.
-   Micrometer + OpenTelemetry.
-   Testcontainers.
-   OpenAPI.

### 11.3 Build worker bilan aloqa

Dastlab PostgreSQL-backed job queue yoki alohida broker tanlash mumkin.
Muhim shartlar: - Atomic job claim. - Retry policy. - Idempotency. -
Lease/heartbeat. - Dead-letter yoki failed job handling. -
Cancellation. - Duplicate worker execution'dan himoya.

Worker Spring Boot API'dan mustaqil process sifatida deploy qilinadi.
Build process API JVM ichida ishga tushirilmaydi.

------------------------------------------------------------------------

## 12. REST API contracts

Barcha endpoint'lar `/api/v1` prefix bilan.

### 12.1 Projects

``` http
GET    /api/v1/projects
POST   /api/v1/projects
GET    /api/v1/projects/{id}
PATCH  /api/v1/projects/{id}
DELETE /api/v1/projects/{id}
POST   /api/v1/projects/{id}/versions
GET    /api/v1/projects/{id}/versions
```

### 12.2 Catalog

``` http
GET /api/v1/catalog/boards
GET /api/v1/catalog/boards/{id}
GET /api/v1/catalog/platforms
GET /api/v1/catalog/toolchains
```

### 12.3 Libraries

``` http
GET    /api/v1/libraries?query=
GET    /api/v1/libraries/{id}
GET    /api/v1/libraries/{id}/versions
POST   /api/v1/projects/{projectId}/dependencies
DELETE /api/v1/projects/{projectId}/dependencies/{dependencyId}
```

### 12.4 Builds

``` http
POST /api/v1/builds
GET  /api/v1/builds/{buildId}
POST /api/v1/builds/{buildId}/cancel
GET  /api/v1/builds/{buildId}/events
GET  /api/v1/builds/{buildId}/artifact
```

`events` uchun SSE tavsiya etiladi. Reconnect va replay uchun sequence
ID qo'llanadi.

### 12.5 API standartlari

-   OpenAPI contract.
-   RFC 9457 Problem Details yoki bir xil standart error envelope.
-   Request validation.
-   Pagination.
-   Idempotency-Key build creation uchun.
-   Correlation ID.
-   UTC timestamp.
-   API versioning.
-   Rate limit headers.
-   Ownership check har bir project/build/artifact request'da.

------------------------------------------------------------------------

## 13. Database va object storage

### 13.1 PostgreSQL entity'lar

-   users
-   refresh_sessions
-   projects
-   project_versions
-   project_file_metadata
-   boards
-   board_package_versions
-   libraries
-   library_versions
-   project_dependencies
-   build_jobs
-   build_events
-   build_artifacts
-   usage_records
-   audit_events

### 13.2 Source va artifact saqlash

Tavsiya: - Metadata PostgreSQL'da. - Source snapshot object
storage'da. - Firmware artifact object storage'da. - DB'da object key,
checksum, size, owner va retention metadata.

### 13.3 Object storage qoidalari

-   Private bucket.
-   Short-lived presigned URL.
-   Content type va size validation.
-   SHA-256 verification.
-   Lifecycle/retention policy.
-   User authorization backend'da tekshiriladi; object key'ni bilish
    access huquqini bermaydi.

------------------------------------------------------------------------

## 14. Authentication va authorization

-   Guest/local mode MVP'da mumkin.
-   Cloud feature uchun account talab qilinadi.
-   Password authentication ishlatilsa Argon2id yoki Spring Security
    tavsiya qilgan zamonaviy password encoder.
-   Access token qisqa muddatli.
-   Refresh token rotation va revoke.
-   Tokenlar client'da secure storage'da.
-   User project'lariga ownership check.
-   Admin/operator role'lari.
-   Build quota va rate limit.
-   Account deletion/export flow.

OAuth2/OIDC provider ishlatilsa, custom auth implementation'ni keraksiz
yozmang.

------------------------------------------------------------------------

## 15. Sync va conflict resolution

MVP: - Manual/explicit cloud sync. - Project snapshot upload. - Server
version va local version taqqoslash. - Conflict bo'lsa avtomatik
overwrite qilmaslik. - User'ga local/server copy yoki duplicate project
tanlovi.

Keyingi bosqich: - File-level sync. - Delta upload. - Background sync. -
Version history/restore. - Conflict merge UX.

------------------------------------------------------------------------

## 16. Non-functional requirements (NFR)

Quyidagi ko'rsatkichlar dastlabki target; real qurilma va infratuzilma
benchmark'idan keyin tasdiqlansin.

  -----------------------------------------------------------------------
  Yo'nalish                           Dastlabki target
  ----------------------------------- -----------------------------------
  App cold start                      Odatdagi qo'llab-quvvatlangan
                                      qurilmalarda \< 3 s target

  Editor responsiveness               Oddiy project'da typing kechikishi
                                      sezilmasin

  API availability                    Beta uchun 99.5% target

  API latency                         Oddiy read API p95 \< 500 ms target

  Build status                        Job eventlari imkon qadar real-time

  Data integrity                      Project save atomic va crash-safe

  Security                            OWASP MASVS asosida tekshiruv

  Accessibility                       Screen reader va scalable text

  Offline                             Project edit va local file access
                                      internetga bog'liq bo'lmasin
  -----------------------------------------------------------------------

Performance target'lar test muhitida o'lchanib, keyin product SLA
sifatida tasdiqlansin.

------------------------------------------------------------------------

## 17. Security threat model

Asosiy tahdidlar: - Zararli project archive. - Build input orqali
command injection. - Untrusted compiler/library code. - Worker escape. -
Cross-user project/artifact access. - Token theft. - Dependency
supply-chain compromise. - API abuse va build resource exhaustion. -
Log/source code'ning ruxsatsiz telemetry'ga ketishi.

Mitigation: - Structured command invocation; shell string
concatenation'dan qochish. - Strict input validation. - Build worker
isolation. - Least privilege. - Egress deny. - Package
checksum/provenance. - Rate limit va quota. - Short-lived signed URLs. -
Secrets manager. - Audit logs. - Dependency/container scanning. - User
opt-in diagnostics.

------------------------------------------------------------------------

## 18. Observability

Mobile: - Crash/ANR. - App version/device/OS metadata. - Build workflow
outcome. - USB upload success/failure reason. - Source code va serial
data default telemetry'dan chiqariladi.

Backend: - Structured logs. - Correlation ID. - Metrics: API latency,
error rate, queue depth, build duration, worker failure, artifact
storage. - Traces: API → queue → worker → artifact. - Alerts: queue
backlog, worker unavailable, repeated build failures, storage threshold.

------------------------------------------------------------------------

## 19. Testing architecture

### Mobile

-   Unit tests.
-   Repository tests.
-   Database migration tests.
-   Compose UI tests.
-   API contract tests.
-   USB adapter tests with fake transport.
-   Real-device hardware tests.
-   Offline/online transition tests.

### Backend

-   Unit tests.
-   Spring integration tests.
-   Testcontainers.
-   Authorization tests.
-   Idempotency/retry tests.
-   Queue concurrency tests.
-   Worker sandbox tests.
-   Load tests.

### End-to-end

-   Create project.
-   Edit source.
-   Select board.
-   Cloud build.
-   Fetch artifact.
-   USB upload on supported Android hardware.
-   Serial monitor.
-   Disconnect/reconnect.
-   Project reopen.

------------------------------------------------------------------------

## 20. Deployment topology

### Development

-   Docker Compose.
-   Spring Boot API.
-   PostgreSQL.
-   Optional Redis.
-   Local object storage emulator.
-   Build worker container.

### Staging

-   Separate database/bucket.
-   Restricted test users.
-   Real build worker.
-   Monitoring.
-   Test board catalog.

### Production

-   API replicas.
-   PostgreSQL managed/HA.
-   Private object storage.
-   Isolated worker pool.
-   Queue/lease coordination.
-   Secrets manager.
-   Backups and restore drills.
-   Rate limit and quotas.
-   Alerting.

Kubernetes'ni faqat worker scaling, scheduling yoki reliability talabi
oqlaganda joriy qiling.

------------------------------------------------------------------------

## 21. Release strategy

-   Internal alpha: project + editor.
-   Technical alpha: cloud build.
-   Hardware alpha: USB upload + serial.
-   Closed beta: library manager, account, sync.
-   Public beta: stability, privacy, support.
-   Production: security review, crash metrics, documented compatibility
    matrix.

Har release uchun: - Versioned changelog. - Migration plan. - Rollback
plan. - Known issues. - Supported board/device matrix. -
Privacy/security review.

------------------------------------------------------------------------

## 22. Ochiq texnik qarorlar --- PoC talab qilinadi

Quyidagi masalalarni taxmin bilan hal qilmang:

1.  KMP uchun editor komponenti.
2.  Android'da local Arduino compiler'ni ishga tushirishning texnik va
    litsenziya imkoniyati.
3.  ESP32-S3 upload uchun USB serial driver va flashing library.
4.  Build worker queue: PostgreSQL, Redis yoki broker.
5.  Object storage provider.
6.  Auth: managed OIDC yoki Spring Security asosidagi auth.
7.  Database access: Room KMP/SQLDelight tanlovi.
8.  iOS BLE/USB device workflow.
9.  Library va board package source trust policy.
10. AI provider, privacy va cost policy.

Har bir PoC natijasi ADR'da yozilsin: test qurilma, versiya, natija,
limitation va qaror.

------------------------------------------------------------------------

## 23. Yakuniy arxitektura yo'nalishi

MicroIDE uchun boshlang'ich tavsiya:

-   **Mobile:** Kotlin Multiplatform + Compose Multiplatform.
-   **Architecture:** Clean Architecture, feature-oriented
    modularization, StateFlow.
-   **Editor:** adapter orqali izolyatsiyalangan komponent; PoC'dan
    keyin tanlash.
-   **Backend:** Spring Boot modular monolith.
-   **Database:** PostgreSQL.
-   **Cache/queue:** talabga qarab Redis yoki boshqa broker.
-   **Build:** alohida isolated worker; Arduino CLI va pinned toolchain
    images.
-   **Storage:** private S3-compatible object storage.
-   **Transport:** REST + SSE.
-   **Android hardware:** USB Host + serial/upload adapterlar.
-   **iOS:** shared domain/UI, platforma cheklovlari tasdiqlangan
    feature'lar.

Arxitekturaning eng muhim sharti: build va hardware imkoniyatlari aniq
adapter/interface orqali boshqarilsin; UI yoki backend domain qatlami
konkret toolchain/USB driver'ga qattiq bog'lanib qolmasin.
