# MicroIDE mobile

Kotlin Multiplatform + Compose Multiplatform. Modul tuzilishi: [ADR-0008](../docs/adr/0008-mobile-module-structure.md).

| Modul | Vazifa |
|---|---|
| `androidApp` | Android application: `MainActivity`, `MicroIdeApplication`, manifest |
| `shared` | Umumiy Compose UI: design system (`designsystem/`), app shell (`App`, `home/`); iOS framework `MicroIdeShared` |
| `core/common` | UI'siz umumiy yadro: `AppResult`/`AppError`, `ErrorMapper`, `Logger`/`LogSink`, `CorrelationId` |
| `iosApp` | SwiftUI entry point (Xcode project macOS'da yaratiladi — [iosApp/README.md](iosApp/README.md)) |

## Buyruqlar

```bash
./gradlew :core:common:testAndroidHostTest :shared:testAndroidHostTest   # unit testlar
./gradlew :androidApp:assembleDebug                                        # APK: androidApp/build/outputs/apk/debug
./gradlew :androidApp:installDebug
./gradlew :shared:iosSimulatorArm64Test                                   # faqat macOS
```

## Qoidalar

- Domain/data kodi faqat `Logger` interfeysini ishlatadi; platforma sink (`platformLogSink()`) ilovada ulanadi.
- Xatolar `AppResult.Failure(AppError)` orqali qaytariladi; UI matni `AppError.code`dan yasaladi.
- Log'larga token, parol, source code va serial data yozilmaydi — `LogRedactor` bu kalitlarni yashiradi.
- Versiyalar faqat `gradle/libs.versions.toml`da.
