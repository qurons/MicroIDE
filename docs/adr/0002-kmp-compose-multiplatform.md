# ADR-0002 — Kotlin Multiplatform + Compose Multiplatform

**Status:** Accepted · **Sana:** 2026-12-13

## Context
Domain, validation, build orchestration state va project manifest logikasi Android va iOS uchun bir xil. UI ham
asosan umumiy (project list, build, serial monitor), faqat editor va USB platformaga xos bo'lishi mumkin.

## Decision
- Mobil ilova Kotlin Multiplatform; UI Compose Multiplatform.
- Domain/use case/repository interface `commonMain`da, platform adapterlar `androidMain`/`iosMain`da.
- Editor va USB faqat interfeys (adapter) orqali ishlatiladi (TAD §4.5, §10.1).

## Alternatives
- Native Android (Jetpack Compose) + keyin SwiftUI — kodni ikki marta yozish.
- Flutter / React Native — Kotlin ekotizimi va USB native kutubxonalari bilan integratsiya qiyinroq.

## Consequences
- iOS build faqat macOS'da tekshiriladi; Windows CI'da iOS target'lar o'tkazib yuboriladi.
- Editor komponenti KMP/Compose bilan mosligi PoC'da tasdiqlanishi shart (ADR-0006).
