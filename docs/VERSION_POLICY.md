# Dependency va version policy (MI-003)

## Qoidalar

1. **Markazlashgan versiyalar.** Mobile: `mobile/gradle/libs.versions.toml`. Backend:
   `backend/gradle/libs.versions.toml` + Spring Boot BOM (BOM boshqaradigan kutubxonalarga versiya yozilmaydi).
   `build.gradle.kts` ichida versiya literal yozish taqiqlanadi.
2. **Dinamik versiya yo'q.** `+`, `latest.release`, `LATEST`, `RELEASE`, version range va production'da
   `-SNAPSHOT` dependency taqiqlanadi.
3. **Gradle wrapper pin.** Ikkala loyiha bir xil Gradle versiyasini (`gradle-wrapper.properties`) ishlatadi,
   `validateDistributionUrl=true`.
4. **Mos keluvchi to'plam.** Kotlin, Compose compiler plugin va KSP (keyin qo'shilsa) bir xil Kotlin
   versiyasiga bog'langan (`version.ref = "kotlin"`). AGP ↔ Gradle ↔ Kotlin mosligi rasmiy jadvallar bilan
   tekshiriladi.
5. **Stable birinchi.** Alpha/beta/RC faqat ADR bilan va sababi yozilgan holda.
6. **Toolchain.** Backend Java toolchain `21` (LTS). Android bytecode JVM 17.

## Yangilash tartibi

- Patch yangilanishlar: oyiga bir marta, bitta PR'da, to'liq test bilan.
- Minor/major: alohida PR, changelog/migration notes o'qiladi, PR'da sabab yoziladi.
- Security advisory: darhol, alohida PR.
- Har bir yangilashdan keyin: `mobile: ./gradlew check :androidApp:assembleDebug`, `backend: ./gradlew test`.

## Joriy baseline (2026-12-13)

| Komponent | Versiya | Izoh |
|---|---|---|
| Gradle | 9.7.0 | ikkala loyiha |
| Android Gradle Plugin | 9.2.0 | KMP kutubxonalar uchun `com.android.kotlin.multiplatform.library` |
| Kotlin | 2.4.10 | |
| Compose Multiplatform | 1.11.1 | Material3 1.9.0 |
| kotlinx.coroutines | 1.11.0 | |
| kotlinx.serialization | 1.11.0 | katalogda, hali ishlatilmagan |
| AndroidX Activity Compose | 1.12.4 | |
| Android SDK | compile 37, target 36, min 26 | compileSdk 37 — Sora Editor AAR talabi (ADR-0006) |
| Sora Editor (`io.github.rosemoe:editor`) | 0.24.7 | LGPL-2.1, faqat Android; ADR-0006 |
| Java (backend) | 21 LTS | |
| Spring Boot | 4.1.3 | 4.1.x'ning so'nggi patch'i; 4.2.0 dastlabki patch'lardan keyin baholanadi |

## Avtomatik tekshiruv (follow-up, MI-154)

CI'da dinamik versiyalar uchun grep-check va dependency vulnerability scan.
