# MicroIDE

**MicroIDE** — **Android**, **iOS** va **Cloud Backend + Web Admin Console** uchun zamonaviy mikrokontroller (Arduino / ESP32) dasturlash muhiti.

## Asosiy imkoniyatlar

- **Obsidian Studio Dizayn Tizimi (Dark + Light):** WCAG 2.1 AA kontrast, **O'zbekcha (UZ) / Русский (RU) / English (EN)** jonli til almashtirish, ikonkali harakat tugmalari va **Obsidian Chip + `</>`** adaptiv ilova ikonkasi.
- **Mobil Ilova (Kotlin Multiplatform + Compose Multiplatform):**
  - **Android (`mobile/androidApp`):** Sora C/C++ kod muharriri, atomik fayl menejeri, ZIP import/export, USB OTG aniqlash + `CdcAcmSerialTransport` Serial Monitor + ESP32/AVR firmware flasher, Android Keystore AES-256-GCM token himoyasi.
  - **iOS (`mobile/iosApp/iosApp.xcodeproj`):** Native SwiftUI host, `IosDiskProjectFileStore` (`NSFileManager`), Apple Keychain (`IosKeychainTokenStore`), SQLDelight (`NativeSqliteDriver`), 120Hz ProMotion va jonli status-bar tema sinxronizatsiyasi.
  - **Foydalanuvchi Profili & Cloud Auth:** 5 xil rangli avatar, Kirish / Ro'yxatdan o'tish, bulut profil sinxronizatsiyasi va Play/App Store talabiga mos hisobni o'chirish (`DELETE /api/v1/auth/account`).
- **Production Backend & Web Admin Panel (`backend/`):**
  - Spring Boot 4 (Java 21), PostgreSQL 17 (Flyway `V1..V7`), MinIO/S3 (AWS SDK v2), `PBKDF2-HMAC-SHA256` auth + OIDC RS256 JWKS, `BuildWorkerRunner` (`arduino-cli` + AVR/ESP32) va SSE build log streaming.
  - Ichki **Obsidian Studio Web Portal & Admin Console** (`/`, `/admin`): server holati, foydalanuvchilar va buildlar monitoringi, jonli firmware build & yuklab olish, OpenAPI v1 Explorer.
- **Production Infratuzilma (`infra/`):**
  - `backend/Dockerfile.worker` (Java 21 glibc + `arduino-cli` + AVR/ESP32 corelar), `infra/docker-compose.prod.yml` + `infra/Caddyfile` (avtomatik Let's Encrypt HTTPS, yopiq DB/MinIO portlar, avtomatik S3 bucket yaratish), `infra/backup-postgres.sh`.

## Tuzilish

```text
mobile/        Kotlin Multiplatform + Compose Multiplatform (androidApp, iosApp, shared, core/*, feature/*)
backend/       Spring Boot 4 modular monolith + Obsidian Studio Web Portal & Admin UI (/, /admin)
build-worker/  Izolyatsiyalangan Arduino CLI build worker konteyner spetsifikatsiyasi
infra/         Local va Production (Caddy Auto-HTTPS + PG 17 + MinIO S3) Docker Compose & backup
docs/          ADR (0001–0011), SDD spetsifikatsiyalar, xavfsizlik, benchmark va release checklist
```

## Tez start

### 1. Backend + Web Admin Panel (`http://localhost:8080/admin`)
```bash
cd backend
./gradlew test
./gradlew bootRun --args='--spring.profiles.active=test --microide.worker.enabled=true --microide.worker.compiler=local-sim'
```

### 2. Android (Testlar + Debug/Release APK)
```bash
cd mobile
./gradlew testAndroidHostTest :androidApp:assembleDebug :androidApp:assembleRelease
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

### 3. iOS (Xcode 16+ / macOS)
```bash
open mobile/iosApp/iosApp.xcodeproj
# yoki CLI orqali:
cd mobile && ./gradlew :core:common:iosSimulatorArm64Test :feature:files:iosSimulatorArm64Test :shared:linkDebugFrameworkIosSimulatorArm64
```

### 4. Production VPS Deploy (Ubuntu 24.04 x86_64)
Batafsil qadamlar: [infra/README.md](infra/README.md) va [docs/release/PUBLIC_RELEASE_CHECKLIST.md](docs/release/PUBLIC_RELEASE_CHECKLIST.md).
