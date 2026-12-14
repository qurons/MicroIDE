# MI-150 — Mobile Security & Privacy Baseline (OWASP MASVS Checklist)

**Status:** Baseline implemented (Android) · **Date:** 2026-12-14

## 1. OWASP MASVS Controls

| MASVS Domain | Control | Implementation | Verification |
|---|---|---|---|
| **MASVS-STORAGE-1** | Auth tokens never stored in plain preferences or SQLite | `SecureTokenStore` contract (`core/common/security`); Android uses `AndroidKeystoreTokenStore` (AES-256-GCM in `AndroidKeyStore`, random 12B IV per save, `MODE_PRIVATE` ciphertext) | `MobileSecurityTest`, `AppGraph` DI wiring |
| **MASVS-STORAGE-2** | App data excluded from cloud/device backups | `android:allowBackup="false"`, `android:fullBackupContent="false"`, `data_extraction_rules.xml` in `AndroidManifest.xml` | Manifest review |
| **MASVS-STORAGE** | ZIP import path traversal & zip-bomb protection | `ZipEntryValidator` blocks `..`, `..\`, absolute paths, drive letters, symlinks, null bytes, file count/size/depth/ratio limits | `MobileSecurityTest` (9 traversal cases + limits + zip-bomb) |
| **MASVS-NETWORK-1** | HTTPS enforced in release builds | `src/main/res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`); debug-only loopback override (`10.0.2.2`, `localhost`, `127.0.0.1`) in `src/debug/`; `UrlSecurity.validateBaseUrl` | `MobileSecurityTest` |
| **MASVS-CRYPTO-1** | Authenticated encryption for secrets at rest | AES-256-GCM (`AES/GCM/NoPadding`, 128-bit tag) with hardware/Keystore-managed key | `AndroidKeystoreTokenStore` |
| **MASVS-CODE-2** | Sensitive data excluded from logs | `StructuredLogger` + `LogRedactor.Default` redacts `token`, `password`, `secret`, `authorization`, `cookie`, `api_key`, `source_code`, `content`, `payload`, `serial_data`; `AuthTokens.toString()` redacted | `StructuredLoggerTest`, `MobileSecurityTest` |

## 2. Privacy Checklist

- [x] Source code is never written to device logs (`LogRedactor.Default` masks `source_code`, `content`, `payload`).
- [x] Serial monitor RX/TX payloads are never written to crash/telemetry logs (`serial_data` masked).
- [x] Authentication tokens are never logged (`AuthTokens.toString()` redacted; `token`/`authorization` masked).
- [x] No third-party analytics/ad SDKs included.
- [x] Cloud build and cloud sync require explicit user action and authenticated session.
- [ ] iOS Keychain implementation of `SecureTokenStore` (tracked with `MI-162` iOS feasibility).
- [ ] On-device Keystore instrumented test on physical Android device (tracked with `MI-155`).
