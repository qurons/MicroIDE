# ADR-0003 — Spring Boot modular monolith

**Status:** Accepted · **Sana:** 2026-12-13

## Context
Backend: identity, project, catalog, library, build, artifact, quota, audit. Boshlang'ich jamoa kichik;
mikroservislar operatsion murakkablikni oshiradi.

## Decision
Bitta Spring Boot deployable, ichida modullar `com.microide.backend.<module>` paketlarida, har birida
`api / application / domain / infrastructure` qatlamlari. Modullar bir-birining repository yoki entity'siga
bevosita murojaat qilmaydi — faqat application service yoki internal event orqali. Build worker bu
monolitga kirmaydi (ADR-0004).

## Alternatives
- Mikroservislar — hozircha erta.
- Modulsiz monolit — chegaralar eroziyasi.

## Consequences
- Modul chegaralarini keyinchalik ArchUnit yoki Spring Modulith testlari bilan majburlash (follow-up).
- Java 21 LTS, Spring Boot 4.x (versiyalar `backend/gradle/libs.versions.toml`da).
