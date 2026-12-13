# ADR-0008 — Mobil Gradle modul tuzilishi

**Status:** Accepted · **Sana:** 2026-12-13

## Context
TAD §4.2 batafsil modul daraxtini taklif qiladi, lekin juda ko'p kichik modul build vaqtini oshiradi. AGP 9 da
`com.android.application` va `org.jetbrains.kotlin.multiplatform` bitta modulda ishlatilishi eskirgan; KMP
kutubxonalari uchun `com.android.kotlin.multiplatform.library` tavsiya qilinadi.

## Decision
Boshlang'ich modullar (mustaqil ownership/test foydasi bo'lganda ko'paytiriladi):

```text
mobile/
  androidApp/        Android application (Activity, manifest, platform wiring)
  shared/            KMP: Compose Multiplatform UI (app shell, design system, feature ekranlar)
  core/common/       KMP: AppResult/AppError, logging, correlation ID — UI'siz, platformaga bog'liq emas
  iosApp/            Xcode entry point (faqat macOS'da build)
```

Keyingi task'larda: `domain/project`, `data/project`, `feature/editor` va h.k. — kerak bo'lganda.

## Consequences
- `core:common` Compose'ga bog'liq emas, shuning uchun domain qatlami UI'siz test qilinadi.
- Versiyalar faqat `mobile/gradle/libs.versions.toml`da (`docs/VERSION_POLICY.md`).
