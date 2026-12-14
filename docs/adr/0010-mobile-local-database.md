# ADR-0010 — Mobil lokal ma'lumotbaza: SQLDelight

**Status:** Accepted · **Sana:** 2026-12-14 · **Manba:** MI-014, TAD §9, ADR-0007 (mobil qismi), ochiq masala #7

## Context

MI-021 lokal loyiha saqlashini (project CRUD, recent, metadata, fayllar) talab qiladi. ADR-0007 mobil DB
qarorini `Proposed` holatda qoldirib, PoC'ni MI-014'ga havola qilgan edi. Nomzodlar: **Room (KMP)** va
**SQLDelight**. Qat'iy cheklovlar (ADR-0003, MI-003): reproducible build, faqat `google()+mavenCentral()`,
dinamik versiya yo'q, Android + iOS'da bir xil ishlashi. Toolchain: Kotlin 2.4.10, AGP 9.2.0, Gradle 9.7.0.

## Taqqoslash (PoC asosida)

| Mezon | **SQLDelight 2.4.1** | Room KMP 2.8.5 |
|---|---|---|
| Manzil | Maven Central | Google Maven |
| KMP | Birinchi sinf (android/iOS/jvm/native) | 2.7+ KMP, lekin Android-markazli |
| Codegen | `.sq` → type-safe Kotlin (plugin) | `@Entity`/`@Dao` + **KSP** |
| Annotation processor | **Yo'q** | **KSP kerak** — Kotlin versiyasiga qattiq bog'liq |
| Migrations | `.sqm` fayllar, testlanadigan | Room `@Database` migration + schema JSON |
| Type-safety | SQL so'rovlari kompilyatsiya paytida tekshiriladi | DAO + query (compile-time tekshiruv) |
| Driver | android-driver / native-driver / sqlite-driver(test) | bundler (Android), KMP driver (iOS) |
| Test | JVM host-test, in-memory `JdbcSqliteDriver` | instrumentation yoki JVM (murakkandroq) |
| Toolchain riski | **Past** — plugin 2.4.1 Gradle 9.7'da ishlagan (tekshirildi) | **Yuqori** — KSP = Kotlin 2.4.10 bilan aniq mos versiya, mo'rt |
| Litsenziya | Apache-2.0 | Apache-2.0 |

## Decision

**SQLDelight 2.4.1** mobil lokal relational DB uchun tanlandi. Sabablar:
1. **KSP yo'q** — annotation processor / KSP Kotlin versiyasiga qattiq bog'langan; bu bleeding-edge toolchain'da
   (Kotlin 2.4.10, AGP 9.2) mo'rt. SQLDelight plugin'i shu muhitda muvaffaqiyatli qurildi va testlandi.
2. **KMP-first** — bitta `.sq` sxema Android va iOS'da bir xil ishlaydi (ADR-0002, ADR-0001).
3. **Type-safe SQL + ochiq migrations** — `ProjectRepository` CRUD va `1.sqm` (v1→v2) migratsiyasi JVM host-test'da
   real SQLite ustida isbotlandi (`core/db`: 5 test yashil).
4. Maven Central — repo siyosatiga mos (JitPack emas; ADR-0006/MI-012 dagi dependency-minimalizm ruhida).

`core/db` moduli: `project.sq` (project jadvali) + `migrations/1.sqm` + `ProjectRepository` + `Preferences`
abstraksiyasi (kalit-qiymat sozlamalari uchun; production impl MI-021). Platform driverlari: androidMain
`android-driver`, iosMain `native-driver`, test `sqlite-driver` (JVM).

## Consequences

- **Plyuslar:** compile-time SQL tekshiruvi, ochiq migration tarixi, KMP bir xilligi, yengil runtime, testlanuvchanlik.
- **Minuslar:** build-time codegen plugini (Gradle konfiguratsiyasi); `.sq` o'rganish egri; sozlamalar (key-value)
  uchun alohida `Preferences` abstraksiyasi kerak (SQLDelight relational-only).
- **Room KMP rad etildi** — KSP bog'liqligi va Android-markazlilik tufayli; iOS qo'llab-quvvatlashi va
  version-churn xavfi yuqori.
- **Keyingi qadamlar (MI-021):** domain model → row mapping (MI-020), `expect/actual createDatabase()` (platform
  driver + fayl yo'li), `Preferences`ning file-backed impl, real migration sinovlari, Android instrumentation testi.
- **Qayta baholash:** agar KSP/Kotlin grafi barqarorlashsa va jamoa DAO/Flow/Room-instrumentation afzalliklarini
  istasa, Room qayta ko'riladi (yangi ADR).

## Alternatives
- **Room KMP** — kuchli, lekin KSP + Android-markazli; bu toolchain'da risk.
- **Raw sqlite (cinterop)** — minimal, lekin type-safety/migration yo'q, kod hajmi katta.
- **kotlinx-serialization fayl store** — oddiy, lekin so'rov/indeks/migratsiya yo'q; loyiha ro'yxati uchun yetarli emas.
