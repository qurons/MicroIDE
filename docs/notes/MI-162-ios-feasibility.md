# MI-162 — iOS Shared App Feasibility & Platform Limitations

**Date:** 2026-12-14 · **Status:** Shared framework verified (`MicroIdeShared.framework` links cleanly for `iosSimulatorArm64`) · **ADR:** [ADR-0001](../adr/0001-android-first.md), [ADR-0002](../adr/0002-kmp-compose-multiplatform.md)

## 1. Verified Shared iOS Capabilities

The full KMP shared module (`:shared:linkDebugFrameworkIosSimulatorArm64`) compiles and links into `MicroIdeShared.framework` with:
- **Compose Multiplatform UI:** Home responsive grid, Projects, File Explorer, Board Browser, Library Manager, Build Workflow, Serial Monitor UI.
- **Persistence:** Native SQLDelight (`NativeSqliteDriver`, `core/db` schema v4).
- **Networking:** Ktor 3.1.1 CIO clients (`KtorBoardApi`, `KtorLibraryApi`, `KtorProjectApi`, `KtorBuildApi` + SSE log resume).
- **Security:** `IosKeychainTokenStore` (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, never backed up to iCloud).
- **Code Editor:** Pure Kotlin C/C++ lexer, incremental analyzer, folding, snippets, Compose fallback editor (`ADR-0006`).

## 2. Explicit iOS Platform Limitations (Never Advertised Until Real-Device Verified)

| Capability | iOS Status | Technical Reason |
|---|---|---|
| **USB Serial / USB OTG Firmware Upload** | **NOT SUPPORTED** | iOS does not expose Android-style generic USB Host (`UsbManager`) bulk/control access for arbitrary CP210x/CH340/FTDI/CDC-ACM adapters without MFi / DriverKit entitlements (iPadOS-only for DriverKit). **USB upload MUST NOT be advertised on iOS.** |
| **Native Sora Code Editor** | **NOT AVAILABLE** | Sora Editor is Android View-based (`ADR-0006`); iOS uses the Compose KMP editor contract. |
| **BLE / Wi-Fi OTA Feasibility** | **FEASIBLE (Post-MVP)** | CoreBluetooth (BLE UART / Nordic NUS) and local Wi-Fi OTA (`ArduinoOTA` / ESP32 HTTP OTA) are supported on iOS without MFi and are the recommended future flashing/monitoring paths for iOS users. |
| **Xcode App Shell** | **Pending macOS Xcode target** | SwiftUI `ContentView` wrapping `MainViewController()` is ready to be mounted inside an Xcode project when iOS beta starts. |
