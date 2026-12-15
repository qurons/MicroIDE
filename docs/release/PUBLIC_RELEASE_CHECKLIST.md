# MicroIDE Public Release Readiness Checklist

This document summarizes operational, security, privacy, and verification gates required before shipping MicroIDE publicly (GitHub public release, Play Store Internal/Closed Testing, and backend production launch).

## 1. Security & Secrets Hygiene
- [x] **No secrets in Git:** `.env`, keystores, JWT private keys, and S3 credentials excluded via `.gitignore` and verified clean in `git log`.
- [x] **Mobile transport & storage hardening (`MI-150`):**
  - Android `network_security_config.xml` blocks cleartext HTTP in release (localhost/10.0.2.2 permitted only for local dev).
  - `UrlSecurity.requireSecureEndpoint()` enforces `https://` for non-local endpoints.
  - Auth tokens stored via `AndroidKeystoreTokenStore` (AES-256-GCM in Android Keystore) on Android and `IosKeychainTokenStore` (`SecItem*` Keychain) on iOS.
  - ZIP archive extraction guarded by `ZipEntryValidator` (blocks Zip-Slip `../`, absolute paths, zip bombs).
- [x] **Backend & Worker hardening (`MI-151`, `MI-152`):**
  - JWT authentication (`AuthPrincipal`) enforced on project and build endpoints; owner isolation verified by integration tests.
  - Per-user/IP token-bucket `RateLimiter` + structured `AuditLogger`.
  - Worker container runs non-root (`uid 10001`), `--network=none`, `--read-only`, `--cap-drop=ALL`, `--pids-limit`, memory/CPU limits (`docs/security/MI-152-worker-security.md`).
  - CI pipeline scans `worker-image` with Trivy (`CRITICAL,HIGH` fail gate, `.github/workflows/ci.yml`).
- [ ] **Production secret rotation (operator pre-launch):** Generate unique production `JWT_SECRET` (>= 256-bit), Postgres password, S3 IAM keys, and Play App Signing upload keystore in secret manager (never committed).

## 2. Data Durability, Backup & Restore Drill
- **PostgreSQL (system of record):** Contains `user_account`, `revoked_refresh_token`, `project`, `project_snapshot`, `job_queue`, `build_job`, `build_log`.
  - Backup command: `infra/backup-postgres.sh` (daily gzipped `pg_dump` with 14-day retention)
  - Restore drill command (run against staging DB before launch): `gunzip -c microide_*.sql.gz | psql "$STAGING_DATABASE_URL"`
  - Verify Flyway migrations `V1`..`V7` apply cleanly from empty DB (verified every test run by Testcontainers PostgreSQL 17).
- **S3 / Object Storage (firmware artifacts):** Enable bucket versioning + 30-day lifecycle expiration for ephemeral build outputs.
- **Mobile local state:** `AtomicDiskProjectFileStore` uses temp-file + atomic rename (`Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`) so mid-write crashes never corrupt user sketches; users can export/import ZIP archives anytime via `ProjectArchiveCodec`.

## 3. Release Rollback Plan
1. **Backend:** Immutable container image tags (`ghcr.io/<org>/microide-backend:<git-sha>`). Flyway migrations `V1`–`V6` are strictly additive (`CREATE TABLE`, `ADD COLUMN ... DEFAULT`), allowing safe rollback of the application container to the previous tag without destructive schema drops.
2. **Mobile (Android Play Store):** Roll out via Staged Rollout (`10% -> 25% -> 50% -> 100%`). If crash-free rate drops below `99.5%`, halt rollout in Play Console and ship hotfix with incremented `versionCode`.

## 4. Privacy Policy Summary (for Play Store Data Safety & GitHub)
- **What stays local on device:** Sketch source files (unless user explicitly signs in and enables cloud sync), USB serial logs, board preferences.
- **What is sent to MicroIDE servers:** Account email/auth token (when signed in), sketch source + board FQBN + locked library list (only when user triggers Cloud Build or Cloud Sync).
- **Optional AI Assistant (`MI-163`):** Strictly opt-in (`AiConsentState.GRANTED`); secrets (Wi-Fi passwords, API keys, Bearer tokens) are redacted client-side before sending; suggestions are advisory-only.
- **Account & data deletion:** Implemented end-to-end (`DELETE /api/v1/auth/account`) with explicit confirmation dialogs in Mobile Profile (`AccountScreen`), Backend Web Portal, and cascading DB cleanup (`user_account`, `project`, `build_job`) plus Keystore/Keychain wipe — compliant with Apple App Store Guideline 5.1.1(v) and Google Play Data Safety.

## 5. Hardware & Store Honesty Gate
- [x] All software unit tests (Backend 39 suites / 143+ tests, Mobile 62 suites / 271+ tests), PostgreSQL 17 `V1..V7` integration tests, Android Debug + R8 Release APKs, native iOS `iosApp.xcodeproj` (`xcodebuild` + iPhone 18 Pro Simulator), and Backend Web Admin Console (`/admin`) verified.
- [ ] **Physical USB OTG bench sign-off (`docs/hardware/MI-155-compatibility-matrix.md`):** Complete physical Arduino Uno + ESP32-S3 flashing test on at least 2 real Android phones before removing the "Software Preview / Hardware Bench Pending" disclaimer from public store listings.
