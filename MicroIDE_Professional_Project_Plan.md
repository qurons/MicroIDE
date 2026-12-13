# MicroIDE --- Professional Mobile Embedded Development IDE

## To'liq loyiha rejasi va texnik spetsifikatsiya

**Versiya:** 1.0\
**Sana:** 2026-12-13\
**Mahsulot yo'nalishi:** Android-first, keyinchalik iOS; Kotlin
Multiplatform; Spring Boot backend; hybrid local + cloud build.

------------------------------------------------------------------------

## 1. Loyiha maqsadi

MicroIDE --- mobil qurilmadan Arduino va boshqa qo'llab-quvvatlanadigan
mikrokontrollerlar uchun dastur yozish, loyihalarni boshqarish,
kompilyatsiya qilish, firmware yaratish va USB orqali qurilmaga yuklash
imkonini beruvchi professional Integrated Development Environment (IDE).

Mahsulot Arduino ProX kabi mobil IDE'larning muqobili bo'lishi bilan
birga, zamonaviy UX, ishonchli build tizimi, kutubxonalar boshqaruvi,
cloud project sync va AI yordamchi imkoniyatlari bilan farqlanadi.

### Mahsulot tamoyillari

1.  **Mobile-first:** kichik ekran uchun qulay, lekin professional
    muharrir.
2.  **Offline-capable:** kod yozish, fayllarni boshqarish va
    qo'llab-quvvatlangan qurilmalarda local build.
3.  **Hybrid build:** mos platformalarda local compilation, qolgan
    holatlarda cloud build.
4.  **Extensible architecture:** yangi board, toolchain va upload
    protokollarini plugin/adapter orqali qo'shish.
5.  **Reproducible builds:** toolchain, board package, library va build
    parametrlarini aniq versiyalash.
6.  **Security by design:** cloud build izolyatsiyasi, autentifikatsiya,
    limitlar va audit.
7.  **AI-assisted, not AI-dependent:** AI yordamchi ixtiyoriy; asosiy
    IDE funksiyalari AI'siz ham ishlaydi.

------------------------------------------------------------------------

## 2. Mahsulot chegarasi va platforma strategiyasi

### 2.1 Platformalar

-   **1-bosqich:** Android --- asosiy mahsulot.
-   **2-bosqich:** iOS --- KMP umumiy qatlamidan foydalanib, platformaga
    xos imkoniyatlarni alohida amalga oshirish.
-   **Backend:** Spring Boot asosidagi cloud xizmatlari.
-   **Desktop:** MVP doirasiga kirmaydi; kelajakda alohida mahsulot
    sifatida baholanadi.

### 2.2 Muhim iOS cheklovi

iOS'da Android'dagi kabi umumiy USB host va serial qurilma tajribasini
takrorlash mumkin deb hisoblamaslik kerak. iOS qurilma ulanishi, tashqi
aksessuarlar va ruxsatlar bo'yicha alohida tekshiruv talab qiladi.
Shuning uchun iOS roadmap'ida cloud build, project editing,
library/project management va BLE kabi ruxsat etilgan yo'llar ustuvor;
USB upload esa faqat aniq qurilma va Apple platforma cheklovlari
tasdiqlangandan keyin rejalashtiriladi.

------------------------------------------------------------------------

## 3. Foydalanuvchi segmentlari va asosiy use case'lar

### Foydalanuvchilar

-   Arduino va ESP32 bilan shug'ullanuvchi havaskorlar.
-   IoT va robotics o'rganuvchilar.
-   Elektronika muhandislari va prototiplovchilar.
-   Ta'lim markazlari va universitet laboratoriyalari.
-   Mobil qurilmada tezkor kod tahrirlash va qurilma diagnostikasini
    xohlovchilar.

### Asosiy user journey

1.  Foydalanuvchi yangi project yaratadi yoki template tanlaydi.
2.  Board va framework tanlaydi.
3.  Kod yozadi, fayllarni boshqaradi va kutubxona qo'shadi.
4.  Build profilini tanlab kompilyatsiya qiladi.
5.  Build natijasi va xatolarni ko'radi.
6.  Qurilmani USB orqali ulaydi yoki cloud'dan firmware faylini oladi.
7.  Qo'llab-quvvatlangan Android qurilmada firmware'ni upload qiladi.
8.  Serial Monitor orqali loglarni kuzatadi.
9.  Project'ni lokal saqlaydi yoki cloud bilan sinxronlaydi.

------------------------------------------------------------------------

## 4. Funksional modullar

### 4.1 Project Manager

**MVP:** - Yangi project yaratish. - Project nomi, tavsifi, board,
framework va target konfiguratsiyasi. - Project ochish, nusxalash,
arxivlash va o'chirish. - Lokal project katalogi. - Recent projects. -
Starter templates.

**Professional:** - Multi-file project. - Project import/export (ZIP). -
Git repository bilan ishlash. - Cloud sync va version history. -
Project-level build profiles. - Project diagnostics va dependency lock.

### 4.2 Code Editor

**MVP:** - C/C++ syntax highlighting. - Line numbers. - Auto-indent. -
Find/replace. - Undo/redo. - Multiple tabs. - Basic bracket matching. -
File tree.

**Professional:** - Code completion. - Diagnostics va inline errors. -
Symbol navigation. - Go to definition. - Code folding. - Minimap (faqat
katta ekranlarda). - Configurable themes va font size. - Snippets. - LSP
integratsiyasi uchun keyingi bosqichdagi arxitektura.

**Muhim tanlov:** muharrir komponentini tanlashdan oldin Android/iOS KMP
integratsiyasi, litsenziya, accessibility, performance, syntax grammar
va LSP imkoniyatlari bo'yicha proof-of-concept (PoC) o'tkazish.
Editor'ni ilovaning qolgan qismidan `CodeEditor` interfeysi orqali
ajratish.

### 4.3 Board & Platform Manager

-   Board katalogi.
-   Board vendor, architecture, MCU, flash/RAM kabi texnik metadata.
-   Board package va core versiyalari.
-   Board options: CPU frequency, flash size, partition, upload speed va
    boshqalar.
-   Board profile'ni project'ga biriktirish.
-   Package install/update/remove.
-   Paketlarning checksum va imzo tekshiruvi.
-   Offline cache.

Dastlabki qo'llab-quvvatlash: - Arduino Uno / Nano / Mega (mos
core'lar). - ESP32 oilasi, jumladan ESP32-S3 (mos ESP32 Arduino core
orqali). - ESP8266 (keyingi release). - STM32 (keyingi release,
toolchain va board package murakkabligi baholangach).

Board'larni "hammasi qo'llab-quvvatlanadi" deb e'lon qilishdan oldin har
bir board uchun compile, upload, serial va regression test talab
qilinadi.

### 4.4 Build & Compiler Engine

Build pipeline: 1. Project manifest'ni tekshirish. 2. Board va framework
konfiguratsiyasini resolve qilish. 3. Library dependency'larni resolve
qilish. 4. Toolchain versiyasini aniqlash. 5. Build command'ni
shakllantirish. 6. Compiler'ni ishga tushirish. 7. Loglarni parse
qilish. 8. Artifact va metadata yaratish. 9. Build natijasini saqlash.

**Local build:** - Android uchun native executable/toolchain mosligi
alohida tekshiriladi. - Toolchain'larni Android sandbox ichida
boshqarish. - Disk, RAM, CPU, batareya va qurilma qizishini hisobga
olish. - Har bir target uchun alohida capability matrix. - Offline
package cache.

**Cloud build:** - Arduino CLI va kerakli toolchain'lar server worker'da
ishlaydi. - Har bir build alohida vaqtinchalik workspace/container'da
bajariladi. - CPU, RAM, disk va timeout limitlari. - Network egress
default holatda yopiq yoki qat'iy allowlist bilan. - Artifact checksum,
build metadata va loglar. - Build job queue va status polling yoki
WebSocket/SSE. - Build'ni cancel qilish.

**Build reproducibility:** - Board package versiyasi. -
Compiler/toolchain versiyasi. - Library versiyalari. - Build flags. -
Source revision/hash. - Build environment image versiyasi. - Yakuniy
artifact SHA-256.

### 4.5 Device Manager

Android: - Android USB Host API. - USB permission flow. - USB device
discovery. - USB-serial transport adapter. - Connection/disconnection
eventlari. - Port settings: baud rate, data bits, parity, stop bits. -
Upload progress. - Upload log. - Serial Monitor.

**Upload adapterlari:** - Arduino-compatible bootloader adapterlari. -
ESP32 serial flashing adapteri (mos esptool workflow). - Keyinchalik
boshqa vendor/protocol adapterlari.

**Eslatma:** USB kabel, OTG adapter, USB chipset, boot mode va telefon
modeli bo'yicha compatibility test zarur. Har bir ESP32-S3 board
avtomatik ravishda bir xil upload tajribasini bermaydi.

iOS: - USB/serial upload alohida feasibility review'dan o'tadi. -
Dastlab project editing, cloud build va firmware export ustuvor. - BLE
faqat qurilma firmware'i va iOS ruxsatlari mos bo'lsa.

### 4.6 Serial Monitor

-   Real-time RX/TX.
-   Baud rate selector.
-   Text/hex ko'rinishi.
-   Timestamp.
-   Auto-scroll.
-   Pause/resume.
-   Clear va export log.
-   Filter/search.
-   Line ending: LF, CR, CRLF.
-   Send command input.
-   Connection status.
-   Log session saqlash.

### 4.7 Library Manager

-   Library qidirish.
-   Versiyalar ro'yxati.
-   Install/update/remove.
-   Dependency resolution.
-   Library metadata va README.
-   Local import (ZIP/folder).
-   License metadata.
-   Checksum va manba tekshiruvi.
-   Project lockfile.

Library manbalarini faqat ishonchli registry yoki foydalanuvchi tanlagan
manbadan olish; build vaqtida noma'lum scriptlarni tekshiruvsiz ishga
tushirmaslik.

### 4.8 Template & Learning Center

-   Blink.
-   Button/LED.
-   PWM.
-   I2C sensor.
-   SPI device.
-   Wi-Fi connection.
-   BLE peripheral/client.
-   ESP32-S3 starter.
-   Serial communication.
-   Sensor dashboard.

Har bir template'da: - Tavsif. - Kerakli komponentlar. - Pin mapping. -
Source code. - Board compatibility. - Build/test status. - Xavfsiz
ulanish bo'yicha ogohlantirishlar.

### 4.9 AI Assistant --- keyingi bosqich

-   Kodni tushuntirish.
-   Compiler xatolarini izohlash.
-   Kod skeleton yaratish.
-   Library va API'dan foydalanishni tushuntirish.
-   Project bo'yicha savol-javob.
-   Serial log'ni umumiy tahlil qilish.
-   Wiring diagram taklifi.

AI hech qachon elektr ulanishini tekshirmasdan xavfsiz deb
kafolatlamasligi kerak. AI tomonidan yaratilgan kod build/test'dan
o'tishi kerak. Foydalanuvchi kodni ko'rib chiqmasdan qurilmaga avtomatik
upload qilinmasin.

### 4.10 Account, Cloud Sync va Subscription

-   Sign up/sign in.
-   Guest mode.
-   Project backup/sync.
-   Project version history.
-   Cloud build quota.
-   Subscription va usage meter (biznes modeli tasdiqlangandan keyin).
-   Device/session management.
-   Account export/delete.

------------------------------------------------------------------------

## 5. Tavsiya etilgan texnologiyalar

Versiyalarni implementatsiya boshlanishida rasmiy release va
compatibility matrix asosida pin qilish kerak. Quyidagi ro'yxat
texnologik yo'nalish bo'lib, aniq versiyalarni muzlatishdan oldin PoC va
rasmiy hujjat tekshiruvi talab etiladi.

### 5.1 Mobile --- Kotlin Multiplatform

  -----------------------------------------------------------------------
  Qatlam                              Tavsiya
  ----------------------------------- -----------------------------------
  Language                            Kotlin

  Multiplatform                       Kotlin Multiplatform

  UI                                  Compose Multiplatform

  Architecture                        Clean Architecture + MVVM/MVI

  Async                               Kotlin Coroutines + Flow

  DI                                  Koin yoki platformaga mos DI

  Serialization                       kotlinx.serialization

  Networking                          Ktor Client

  Local DB                            SQLDelight yoki Room KMP (platforma
                                      talablari tekshiriladi)

  Preferences                         Multiplatform Settings yoki
                                      DataStore adapter

  File access                         expect/actual platform abstraction

  Logging                             Kermit yoki Kotlin Logging

  Testing                             kotlin.test, Turbine, MockK/Kotest
                                      (moslikni tekshirish)

  Navigation                          Compose Multiplatform navigation
                                      yechimi, stable API asosida
  -----------------------------------------------------------------------

**Arxitektura tavsiyasi:** business logic, project model, build
orchestration API, repository contract va domain use case'lar
`commonMain`da. USB, file picker, permission, background execution va
platforma-specific compiler runner `androidMain`/`iosMain`da.

### 5.2 Android-specific

-   Android SDK.
-   Jetpack/Compose Android integrations.
-   Android USB Host API.
-   Android Storage Access Framework.
-   WorkManager --- davomli/scheduled ishlar uchun, ammo real-time USB
    session uchun emas.
-   Keystore --- token va maxfiy ma'lumotlar.
-   App Links/Deep Links.
-   Android foreground service faqat platforma siyosati ruxsat bergan
    zarur uzoq operatsiyalar uchun.

### 5.3 Backend --- Spring Boot

-   Java 21 yoki tashkilot tanlagan LTS JDK.
-   Spring Boot 4.x (kerakli kutubxonalar mosligi tasdiqlangach).
-   Spring Web / WebFlux --- API workload'iga qarab tanlash; ikkalasini
    sababsiz aralashtirmaslik.
-   Spring Security.
-   OAuth2 Resource Server / JWT.
-   Spring Data JPA.
-   PostgreSQL.
-   Flyway yoki Liquibase --- bittasini tanlash.
-   Redis --- cache, rate limit va vaqtinchalik job state zarur bo'lsa.
-   Spring Actuator.
-   OpenAPI.
-   Testcontainers.
-   Micrometer + Prometheus.
-   OpenTelemetry.
-   Object storage: S3-compatible storage.
-   Message broker: dastlab PostgreSQL job table yoki Redis queue;
    keyinchalik hajm talab qilsa RabbitMQ/Kafka.

### 5.4 Cloud build infrastructure

-   Docker/OCI container.
-   Build worker image'lari.
-   Job queue.
-   Isolated workspace.
-   Resource quotas.
-   Artifact object storage.
-   Log streaming.
-   Cleanup scheduler.
-   Worker health monitoring.

**Muhim:** user-submitted code'ni Spring Boot API process ichida
bevosita ishga tushirmang. Build'lar alohida, cheklangan
worker/container muhitida bajarilsin.

### 5.5 DevOps

-   GitHub yoki GitLab.
-   Gradle Kotlin DSL.
-   GitHub Actions/GitLab CI.
-   Docker.
-   Docker Compose --- local development.
-   Kubernetes --- faqat worker va API hajmi buni talab qilganda.
-   Terraform --- infra-as-code, cloud bosqichida.
-   SonarQube yoki Detekt/Ktlint.
-   Dependency vulnerability scanning.
-   SBOM generation.
-   Container image scanning.

------------------------------------------------------------------------

## 6. Yuqori darajadagi arxitektura

``` text
┌──────────────────────────────────────────────────────────┐
│                    MicroIDE Mobile                        │
│                                                          │
│  Compose UI                                               │
│      │                                                   │
│  Presentation (ViewModel / State)                         │
│      │                                                   │
│  Domain Use Cases                                         │
│      │                                                   │
│  Data Repositories                                        │
│      ├── Local Project DB / File System                   │
│      ├── Build Client                                     │
│      ├── Cloud Sync Client                                │
│      └── Device Abstraction                               │
│              ├── Android USB Host                        │
│              └── iOS Device Capability Adapter            │
└───────────────────────┬──────────────────────────────────┘
                        │ HTTPS / WebSocket or SSE
                        ▼
┌──────────────────────────────────────────────────────────┐
│                 Spring Boot Backend                       │
│                                                          │
│  API Gateway / REST API                                  │
│      ├── Identity & User                                 │
│      ├── Project & Sync                                   │
│      ├── Board Catalog                                    │
│      ├── Library Catalog                                  │
│      ├── Build Orchestrator                               │
│      ├── Artifact Service                                 │
│      └── Usage & Quota                                    │
│                                                          │
│  PostgreSQL     Redis (optional)      Object Storage      │
│                        │                                 │
│                   Build Queue                             │
└────────────────────────┬─────────────────────────────────┘
                         ▼
┌──────────────────────────────────────────────────────────┐
│                 Isolated Build Workers                    │
│                                                          │
│  Arduino CLI / Platform Toolchains / esptool             │
│      ├── Compile                                         │
│      ├── Generate firmware                               │
│      ├── Collect logs                                    │
│      └── Upload artifact                                 │
└──────────────────────────────────────────────────────────┘
```

### 6.1 Mobile layer boundaries

Tavsiya etilgan modul tuzilishi:

``` text
mobile/
  composeApp/
  shared/
    core/
      common/
      model/
      database/
      network/
      design-system/
      testing/
    feature/
      onboarding/
      projects/
      editor/
      boards/
      libraries/
      build/
      devices/
      serial-monitor/
      settings/
    domain/
      project/
      build/
      device/
      library/
    data/
      project/
      build/
      catalog/
      sync/
  androidApp/
  iosApp/
```

Kichik jamoa uchun dastlab Gradle modul sonini me'yorida saqlang. Har
bir feature'ni alohida modulga ajratish faqat build va ownership foydasi
bo'lganda amalga oshirilsin.

### 6.2 Backend service boundaries

Dastlab **modular monolith** tavsiya qilinadi. Microservice'larni
boshidan ko'paytirish shart emas.

``` text
backend/
  app/
  modules/
    identity/
    users/
    projects/
    catalog/
    libraries/
    builds/
    artifacts/
    quotas/
    notifications/
  build-worker/
  shared/
```

Build worker alohida deployable process bo'lishi kerak. Qolgan domain
modullari dastlab bitta Spring Boot deployment ichida qolishi mumkin.

------------------------------------------------------------------------

## 7. Backend API dizayni

API'lar `/api/v1` prefix bilan versiyalansin. Barcha request/response
JSON formatida, binary artifact esa object storage orqali berilsin.

### 7.1 Identity

``` http
POST /api/v1/auth/register
POST /api/v1/auth/login
POST /api/v1/auth/refresh
POST /api/v1/auth/logout
GET  /api/v1/users/me
```

Production'da password'larni xavfsiz hash qilish, token rotation,
refresh token revoke va brute-force rate limit talab qilinadi. Tashqi
identity provider tanlansa, OAuth2/OIDC oqimi ishlatiladi.

### 7.2 Projects

``` http
GET    /api/v1/projects
POST   /api/v1/projects
GET    /api/v1/projects/{projectId}
PATCH  /api/v1/projects/{projectId}
DELETE /api/v1/projects/{projectId}
POST   /api/v1/projects/{projectId}/archive
GET    /api/v1/projects/{projectId}/versions
POST   /api/v1/projects/{projectId}/sync
```

Project source fayllari katta bo'lishi mumkin. Metadata'ni
PostgreSQL'da, source snapshot'larni esa object storage'da saqlash
variantini baholang.

### 7.3 Board catalog

``` http
GET /api/v1/catalog/boards
GET /api/v1/catalog/boards/{boardId}
GET /api/v1/catalog/boards/{boardId}/versions
GET /api/v1/catalog/platforms
```

### 7.4 Libraries

``` http
GET  /api/v1/libraries?query=
GET  /api/v1/libraries/{libraryId}
GET  /api/v1/libraries/{libraryId}/versions
POST /api/v1/projects/{projectId}/libraries
DELETE /api/v1/projects/{projectId}/libraries/{libraryId}
```

### 7.5 Build

``` http
POST /api/v1/builds
GET  /api/v1/builds/{buildId}
POST /api/v1/builds/{buildId}/cancel
GET  /api/v1/builds/{buildId}/logs
GET  /api/v1/builds/{buildId}/artifact
```

Build request quyidagilarni o'z ichiga oladi: - project snapshot yoki
source reference; - board ID va package version; - framework/core
version; - library lock; - build options; - idempotency key.

Build status:
`QUEUED → PREPARING → COMPILING → PACKAGING → SUCCEEDED | FAILED | CANCELLED | TIMED_OUT`

### 7.6 Artifact

-   Firmware fayli.
-   SHA-256 checksum.
-   File size.
-   Board target.
-   Build ID.
-   Toolchain metadata.
-   Expiry/retention policy.

------------------------------------------------------------------------

## 8. Ma'lumotlar modeli

Asosiy jadvallar:

  Entity                   Muhim maydonlar
  ------------------------ ---------------------------------------------
  users                    id, email, status, created_at
  projects                 id, owner_id, name, description, visibility
  project_versions         id, project_id, version, source_hash
  project_files            id, version_id, path, object_key
  boards                   id, vendor, name, architecture
  board_package_versions   id, board_id, version, checksum
  libraries                id, name, source, license
  library_versions         id, library_id, version, checksum
  project_dependencies     project_id, library_version_id
  build_jobs               id, owner_id, status, target, created_at
  build_artifacts          id, build_id, object_key, sha256, size
  usage_records            id, owner_id, operation, units
  refresh_sessions         id, user_id, token_hash, expires_at

### Data design qoidalari

-   ID uchun UUID/ULID.
-   `created_at`, `updated_at`.
-   Optimistic locking kerakli entity'larda.
-   Unique constraint va foreign key.
-   Soft delete faqat biznes talabi bo'lsa.
-   Source fayllarni DB'da katta text blob sifatida saqlashdan oldin
    object storage variantini baholash.
-   User data export/delete jarayonini oldindan loyihalash.

------------------------------------------------------------------------

## 9. Local va Cloud build qarorini boshqarish

Mobile app `BuildCapabilityResolver` orqali target uchun mavjud
yo'llarni aniqlaydi.

``` text
Build request
   |
   v
Target capability lookup
   |
   +-- Local toolchain available?
   |       |
   |       +-- Yes --> Local build
   |       |
   |       +-- No --> Cloud build available?
   |                    |
   |                    +-- Yes --> Cloud build
   |                    +-- No --> Explain unsupported target
   |
   v
Validate artifact metadata
```

Foydalanuvchiga build mode tanlash imkoniyati berilsin: - Automatic
(default). - Local only. - Cloud only.

Cloud build uchun internet, quota va server availability tekshiriladi.
Local build uchun toolchain versiyasi, disk space va target support
tekshiriladi.

------------------------------------------------------------------------

## 10. UX/UI va dizayn tizimi

### 10.1 Asosiy navigatsiya

Bottom navigation: 1. Projects 2. Boards 3. Libraries 4. Devices 5.
Settings

Editor ochilganda alohida full-screen workspace: - Top bar: project,
board, save state. - Editor tabs. - File explorer drawer/pane. -
Build/Upload actions. - Bottom panel: Problems, Build Output, Serial
Monitor, Terminal (faqat ruxsat etilgan app terminali; umumiy shell
emas).

### 10.2 Design system

-   Material 3 asosidagi Compose design system.
-   Dynamic color --- Android'da ixtiyoriy.
-   Light/dark theme.
-   Typography scale.
-   Spacing va shape tokens.
-   Accessible contrast.
-   Touch target va screen reader support.
-   Landscape/tablet layout.
-   Editor font va line-height sozlamalari.
-   Responsive window size classes.

### 10.3 UX holatlari

Har bir feature uchun quyidagilar dizayn qilinsin: - Loading. - Empty
state. - Error. - Offline. - Permission denied. - Unsupported board. -
USB disconnected. - Build queued/running/failed. - Sync conflict. -
Storage low.

------------------------------------------------------------------------

## 11. Security va privacy

### Mobile

-   Tokenlarni Android Keystore/iOS Keychain'da saqlash.
-   HTTPS only.
-   Certificate validation.
-   Project fayllariga minimal permission.
-   Import qilingan ZIP'larda path traversal himoyasi.
-   Sensitive loglarni yashirish.
-   Dependency provenance va checksum tekshiruvi.

### Backend

-   Spring Security.
-   OAuth2/OIDC yoki xavfsiz token-based auth.
-   RBAC/ownership enforcement.
-   Per-user/IP rate limit.
-   Input validation.
-   Request size limit.
-   Audit log.
-   Secrets manager.
-   DB least-privilege account.
-   Backup/restore test.

### Cloud build sandbox

Bu tizimning eng muhim xavfsizlik qismi: - Har bir build izolyatsiya
qilingan worker'da. - Root bo'lmagan user. - Read-only base image. -
Ephemeral workspace. - CPU/RAM/PID/disk limit. - Timeout. - Network
egress default deny. - Secret'lar build environment'ga berilmasin. -
Artifact type/size validation. - Worker cleanup. - Build image'lar pin
qilingan va skanerdan o'tgan bo'lsin.

------------------------------------------------------------------------

## 12. Test strategiyasi

### Mobile tests

-   Unit tests: use case, state reducer, validators.
-   Repository tests.
-   Database migration tests.
-   API contract tests.
-   Compose UI tests.
-   Android USB abstraction tests.
-   File import/export tests.
-   Offline/online transition tests.
-   Performance tests.

### Backend tests

-   Unit tests.
-   Spring integration tests.
-   Testcontainers: PostgreSQL, Redis (ishlatilsa).
-   Security/authorization tests.
-   API contract tests.
-   Build orchestration tests.
-   Worker isolation tests.
-   Load tests.
-   Backup/restore tests.

### Hardware compatibility lab

Har bir release oldidan kamida: - Turli Android telefonlar. - USB-C OTG
va kabel kombinatsiyalari. - Arduino Uno/Nano/Mega. - ESP32. -
ESP32-S3. - Turli USB-to-UART chipsetlar. - Turli baud rate va boot mode
holatlari.

Test matritsasi: device model, Android version, board revision, USB
chipset, cable, app version, upload result, serial result.

### Release quality gates

-   Unit/integration testlar o'tgan.
-   Static analysis o'tgan.
-   Dependency scan o'tgan.
-   No critical/high unresolved security issue.
-   Crash-free session va ANR metrikalari belgilangan chegarada.
-   Migration rollback/forward strategy tekshirilgan.
-   Build reproducibility sample tekshirilgan.

------------------------------------------------------------------------

## 13. Observability va monitoring

-   Structured JSON logs.
-   Correlation ID / trace ID.
-   Micrometer metrics.
-   OpenTelemetry tracing.
-   Prometheus/Grafana.
-   Error tracking (masalan, Sentry yoki mos alternativ).
-   Build success/failure rate.
-   Queue wait time.
-   Build duration p50/p95.
-   Worker CPU/RAM.
-   Artifact storage usage.
-   API latency/error rate.
-   Mobile crash-free users.
-   USB upload success rate.

Privacy tamoyili: source code va serial loglar default holatda
telemetry'ga yuborilmasin. Foydalanuvchi diagnostika yuborishni aniq
tasdiqlasin.

------------------------------------------------------------------------

## 14. CI/CD va repository strategiyasi

### Monorepo tavsiyasi

``` text
microide/
  mobile/
  backend/
  build-worker/
  infra/
  docs/
  .github/ or .gitlab/
```

### CI pipeline

**Mobile:** 1. Gradle validation. 2. Ktlint/Detekt. 3. Unit tests. 4.
Android assemble. 5. Compose/UI tests. 6. Dependency scan. 7. Signed
release build (protected pipeline).

**Backend:** 1. Compile. 2. Unit tests. 3. Integration tests. 4. Static
analysis. 5. Container build. 6. Image scan. 7. Staging deploy. 8. Smoke
tests. 9. Production approval.

**Worker:** 1. Toolchain version verification. 2. Container build. 3.
SBOM. 4. Image scan. 5. Known sample builds. 6. Publish immutable image
tag.

Secrets hech qachon repository'ga commit qilinmasin.

------------------------------------------------------------------------

## 15. Development roadmap

Quyidagi muddatlar kichik, tajribali jamoa uchun taxminiy reja. Yakka
ishlab chiqishda yoki hardware compatibility muammolarida muddat
uzayishi mumkin.

### Phase 0 --- Discovery & technical validation (2 hafta)

**Vazifalar:** - Product requirement hujjati. - Android-first platform
qarori. - KMP va Compose Multiplatform PoC. - Editor komponenti PoC. -
Android USB serial PoC. - Arduino CLI cloud build PoC. - ESP32-S3
build/upload PoC. - iOS feasibility review. - Architecture Decision
Records (ADR).

**Chiqish natijasi:** texnik risklar va MVP scope tasdiqlangan.

### Phase 1 --- Foundation (2--3 hafta)

-   Monorepo.
-   Gradle convention plugins.
-   KMP project skeleton.
-   Design system.
-   Navigation.
-   DI/network/database.
-   Spring Boot modular monolith.
-   PostgreSQL schema.
-   CI pipeline.
-   Dev/staging environment.

**Chiqish natijasi:** build qilinadigan mobil va backend skeleton.

### Phase 2 --- Project Manager + Editor (3--4 hafta)

-   Project CRUD.
-   File tree.
-   Local persistence.
-   Editor integration.
-   Tabs.
-   Syntax highlighting.
-   Find/replace.
-   Import/export.
-   Templates.

**Chiqish natijasi:** telefonda kod yozish va project saqlash mumkin.

### Phase 3 --- Cloud Build MVP (3--4 hafta)

-   Board catalog.
-   Build API.
-   Build queue.
-   Isolated worker.
-   Arduino CLI.
-   Compile logs.
-   Artifact storage.
-   Build status UI.
-   ESP32 core build PoC.

**Chiqish natijasi:** tanlangan board'lar uchun cloud compilation.

### Phase 4 --- USB Device & Serial (3--5 hafta)

-   USB discovery.
-   Permission handling.
-   Serial transport.
-   Serial Monitor.
-   Upload adapter.
-   Arduino upload.
-   ESP32/ESP32-S3 upload.
-   Device compatibility tests.

**Chiqish natijasi:** Android'dan mos board'ga firmware yuklash.

### Phase 5 --- Libraries, sync, account (3--4 hafta)

-   Library catalog.
-   Dependency resolver.
-   Local cache.
-   Auth.
-   Project cloud sync.
-   Conflict handling.
-   Version history.
-   Usage quota.

**Chiqish natijasi:** ko'p qurilmali cloud project workflow.

### Phase 6 --- Professional editor & quality (4--6 hafta)

-   Completion.
-   Diagnostics.
-   Symbol navigation (imkoniyatga qarab).
-   Code formatting.
-   Snippets.
-   Better search.
-   Performance profiling.
-   Accessibility.
-   Tablet/landscape.
-   Security hardening.

**Chiqish natijasi:** professional beta.

### Phase 7 --- iOS & advanced features (alohida 6+ hafta)

-   KMP shared logic.
-   iOS UI integration.
-   iOS storage/file handling.
-   Cloud build UX.
-   BLE/device workflows feasibility.
-   App Store policy review.
-   iOS-specific testing.

**Chiqish natijasi:** iOS beta, faqat iOS'da real ishlashi tasdiqlangan
imkoniyatlar bilan.

------------------------------------------------------------------------

## 16. MVP scope --- nimani birinchi chiqaramiz?

MVP'ni juda kengaytirmaslik kerak.

### MVP ichida

-   Android app.
-   Kotlin Multiplatform project structure.
-   Compose UI.
-   Project Manager.
-   C/C++ editor.
-   Arduino Uno va ESP32-S3 uchun dastlabki board profiles.
-   Cloud build.
-   Build logs.
-   Firmware artifact download.
-   Android USB serial.
-   ESP32-S3 upload --- PoC va testdan o'tgach.
-   Serial Monitor.
-   Local project storage.
-   Basic Library Manager.

### MVP'dan keyinga qoldiriladi

-   iOS USB firmware upload.
-   STM32 va juda ko'p board'lar.
-   Full LSP support.
-   Visual circuit simulator.
-   Real-time multi-user collaboration.
-   AI agentning avtomatik kod o'zgartirishi.
-   Kubernetes (zarurat paydo bo'lmaguncha).
-   Microservices decomposition.

------------------------------------------------------------------------

## 17. Definition of Done

Feature "tayyor" hisoblanishi uchun: 1. Acceptance criteria bajarilgan.
2. Unit va kerakli integration testlar mavjud. 3. Loading/error/offline
state'lar ishlaydi. 4. Accessibility va responsive holat tekshirilgan.
5. Security/privacy talablari bajarilgan. 6. Log/metric kerakli joyda
mavjud. 7. API va arxitektura hujjatlari yangilangan. 8. Manual test
checklist bajarilgan. 9. Regression test o'tgan. 10. Release notes
tayyor.

------------------------------------------------------------------------

## 18. AI coding workflow --- boshqa AI modellar bilan ishlash

Kod boshqa AI modellar yordamida yozilishi rejalashtirilgani uchun, har
bir vazifani aniq va kichik deliverable'larga bo'lish kerak.

### AI'ga beriladigan har bir task tarkibi

1.  **Context:** loyiha arxitekturasi va tegishli modul.
2.  **Goal:** bitta aniq vazifa.
3.  **Constraints:** ishlatiladigan texnologiya va versiyalar.
4.  **Interfaces:** mavjud API, class va contract'lar.
5.  **Acceptance criteria:** tekshiriladigan natijalar.
6.  **Tests:** yozilishi shart bo'lgan testlar.
7.  **Out of scope:** AI o'zgartirmasligi kerak bo'lgan qismlar.

### Tavsiya etilgan hujjatlar

``` text
docs/
  PRODUCT_REQUIREMENTS.md
  ARCHITECTURE.md
  MOBILE_ARCHITECTURE.md
  BACKEND_ARCHITECTURE.md
  BUILD_PIPELINE.md
  DEVICE_COMPATIBILITY.md
  API_CONTRACTS.md
  DATABASE_SCHEMA.md
  SECURITY.md
  TEST_STRATEGY.md
  ADR/
    0001-android-first.md
    0002-hybrid-build.md
    0003-modular-monolith.md
    0004-editor-selection.md
```

### AI coding qoidalari

-   Avval plan, keyin kod.
-   Bir task'da bir modul yoki bitta kichik vertical slice.
-   AI yaratgan kodni compile va test qilmasdan merge qilmaslik.
-   Dependency versiyalarini AI'ga taxminan tanlatmaslik; version
    catalog'da markazlashtirish.
-   API contract'ni frontend/backend parallel ish boshlashdan oldin
    kelishish.
-   USB va compiler kabi murakkab qismlarda avval minimal PoC.
-   AI yozgan security-sensitive kodni alohida review qilish.
-   Katta refactor'ni kichik PR'larga bo'lish.

------------------------------------------------------------------------

## 19. Asosiy texnik risklar

  -----------------------------------------------------------------------
  Risk                    Ta'sir                  Kamaytirish
  ----------------------- ----------------------- -----------------------
  Android local compiler  Yuqori                  Cloud build'dan
  murakkabligi                                    boshlash, target
                                                  bo'yicha PoC

  USB OTG mosligi         Yuqori                  Hardware test matrix

  ESP32 toolchain hajmi   Yuqori                  On-demand install,
                                                  cache, cloud fallback

  iOS USB cheklovlari     Yuqori                  iOS feasibility alohida

  Editor performance      O'rta/Yuqori            Editor PoC, katta fayl
                                                  benchmark

  Cloud build xavfsizligi Juda yuqori             Isolated ephemeral
                                                  worker

  Dependency license      O'rta                   License inventory va
                                                  review

  Build reproducibility   Yuqori                  Version pin, lockfile,
                                                  checksum

  AI-generated code       O'rta                   Review, tests, static
  sifati                                          analysis
  -----------------------------------------------------------------------

------------------------------------------------------------------------

## 20. Birinchi 10 ta bajariladigan task

1.  Product Requirements Document (PRD)ni tasdiqlash.
2.  KMP + Compose Multiplatform starter project yaratish.
3.  Android USB Host API bilan ESP32-S3 qurilmasini aniqlash PoC.
4.  USB serial orqali oddiy ma'lumot almashish PoC.
5.  Editor komponentlarini texnik taqqoslash va PoC.
6.  Spring Boot modular monolith skeleton.
7.  Arduino CLI bilan serverda minimal build.
8.  ESP32 Arduino core bilan ESP32-S3 firmware build.
9.  Build API va mobile build screen'ni ulash.
10. ESP32-S3 uchun upload adapter PoC.

------------------------------------------------------------------------

## 21. Rasmiy texnik manbalar

Implementatsiya oldidan rasmiy hujjatlarning ayni paytdagi holati va
compatibility talablarini tekshiring.

### Kotlin / KMP / Compose

-   Kotlin Multiplatform: https://kotlinlang.org/docs/multiplatform.html
-   Kotlin Multiplatform project setup:
    https://kotlinlang.org/docs/multiplatform-get-started.html
-   Compose Multiplatform:
    https://www.jetbrains.com/compose-multiplatform/
-   Android Developers: https://developer.android.com/

### Android hardware

-   USB Host:
    https://developer.android.com/develop/connectivity/usb/host
-   Storage Access Framework:
    https://developer.android.com/guide/topics/providers/document-provider

### Backend

-   Spring Boot: https://docs.spring.io/spring-boot/
-   Spring Security: https://docs.spring.io/spring-security/reference/
-   Spring Data JPA: https://docs.spring.io/spring-data/jpa/reference/

### Embedded build tools

-   Arduino CLI: https://arduino.github.io/arduino-cli/
-   Arduino platform specification:
    https://arduino.github.io/arduino-cli/latest/platform-specification/
-   Espressif ESP-IDF: https://docs.espressif.com/projects/esp-idf/
-   Espressif esptool: https://docs.espressif.com/projects/esptool/

### Engineering

-   OWASP MASVS: https://mas.owasp.org/MASVS/
-   OWASP ASVS:
    https://owasp.org/www-project-application-security-verification-standard/
-   OpenTelemetry: https://opentelemetry.io/docs/

------------------------------------------------------------------------

## 22. Yakuniy tavsiya

MicroIDE'ni birinchi kundan microservices arxitekturasida qurish shart
emas. Eng oqilona yo'l:

1.  **KMP + Compose Multiplatform** bilan Android-first mobil IDE.
2.  **Spring Boot modular monolith** bilan API va biznes modullar.
3.  **Alohida isolated build worker** bilan cloud compilation.
4.  **Android USB Host abstraction** bilan qurilmaga ulanish.
5.  **Hybrid build strategy** bilan local imkoniyatlar tayyor bo'lganda
    bosqichma-bosqich qo'shish.
6.  **ESP32-S3 va Arduino Uno** bilan haqiqiy hardware validation.
7.  iOS'ni umumiy kod va real platforma imkoniyatlari tasdiqlangach
    chiqarish.

Eng muhim mahsulot mezoni --- ko'p funksiya emas, balki foydalanuvchi
telefonida project yaratib, kod yozib, build qilib, mos
mikrokontrollerga ishonchli firmware yuklay olishi.

**Birinchi release uchun muvaffaqiyat mezoni:** Android'da project →
edit → cloud build → firmware artifact → USB upload → Serial Monitor
jarayoni tanlangan Arduino va ESP32-S3 board'larda takroran,
hujjatlashtirilgan testlardan o'tishi.
