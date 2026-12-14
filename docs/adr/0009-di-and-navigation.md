# ADR-0009 — Mobil DI va navigation

**Status:** Accepted · **Sana:** 2026-12-14 · **Manba:** MI-012, TAD §4.5, §10, ochiq masala #11

## Context

MI-010–013 va EPIC 07 PoC'larida ekranlar bog'liqliklarini `remember { ... }` ichida o'zi yaratardi va
routing `App()` ichidagi `mutableStateOf(Route)` bilan qo'lda yozilgan edi. Katta feature'lar (project,
build, upload) kelganda bu yondashuv:
- testlanishni qiyinlashtiradi (screen → konkret controller),
- dependency grafini markazlashtirmaydi,
- iOS/Android'da bir xil bo'lmagan wiring xavfini yaratadi.

Talab: ekranlar kerakli use case/controller'ni **DI orqali** olsin; **navigation** unit/UI test bilan
tekshirilsin; app startup graph aniq bo'lsin. Qoida: reproducible build, `google()+mavenCentral()` repository
siyosati, dinamik versiya yo'q (ADR-0003, MI-003).

## PoC va taqqoslash

### DI

| Variant | Manzil | KMP | Test | Cheklov |
|---|---|---|---|---|
| **Manual AppGraph + CompositionLocal** (tanlandi) | platforma API | Ha | oson (konstruktor + fake) | 0 qo'shimcha dependency |
| Koin | `io.insert-koin:koin-*` (Maven Central) | Ha | yaxshi (`checkModules`) | runtime reflection, version grafi, modul boilerplate |
| kotlin-inject | Maven Central | Ha | yaxshi | compile-time processor, KMP+AGP9 plugin sozlamasi |

### Navigation

| Variant | Manzil | KMP | Cheklov |
|---|---|---|---|
| **Typed back-stack `Navigator`** (tanlandi) | platforma API | Ha | 0 dependency; deklarativ stack |
| Voyager | `cafe.adriel.voyager:*` (Maven Central) | Ha | qo'shimcha API yuzi, version grafi |
| Decompose | Maven Central | Ha | arxitektura og'irligi (component lifecycle) |
| androidx.navigation | google() | **Android-only** | KMP emas — iOS'da yo'q |

## Decision

1. **DI: manual `AppGraph`** (`com.microide.app.di`). Startda bir marta quriladi, `LocalAppGraph`
   CompositionLocal orqali beriladi. Og'ir/stateful obyektlar `by lazy` (graph-lifetime singleton). Android
   graph'ni `MicroIdeApplication` loggeri bilan `MainActivity` quradi; iOS default graph ishlatadi.
   Ekranlar bog'liqlikni **parametr sifatida** oladi (masalan `SerialMonitorScreen(monitor, onBack)`) —
   shell graph'dan uzatadi. Bu "screen → use case" bog'liqligini markazlashtiradi va almashtirishni oson qiladi.
2. **Navigation: typed `Navigator` back-stack** (`com.microide.app.navigation`). `sealed interface Route`
   (Home/EditorLab/UsbLab/SerialMonitor), `Navigator.navigate/replace/back/popToRoot` holatini `StateFlow`da
   ushlaydi; `NavHost` tepadagi route'ni render qiladi. `androidx.navigation` KMP bo'lmagani uchun rad etildi.
3. **Frameworklar keyinga qoldiriladi.** Koin / Voyager / Decompose — qabul qilingan variantlar, lekin
   hozirgi graph hajmi (bir nechta controller) uchun qo'shimcha dependency va version churn kerak emas.

## Consequences

- **Plyuslar:** 0 yangi dependency → to'liq reproducible, Android+iOS'da bir xil, `Navigator`/`AppGraph`
  oddiy unit test bilan qoplanadi (100/100 mobil test yashil; `NavigatorTest` stack holatlarini, `AppGraphTest`
  singleton/logger'ni tekshiradi).
- **Minuslar:** scope/yashovsiklik (lifecycle-aware DI, scoped components) qo'lda; katta graph'da AppGraph
  katta bo'lib ketishi mumkin.
- **Qayta baholash triggerlari (yangi ADR bilan almashtiriladi):**
  - AppGraph ~8–10+ bog'liqlikka yetganda yoki scoped/feature-scoped container kerak bo'lsa → **Koin**
    (Maven Central, KMP) ga o'tish.
  - Navigate-with-args / deep-link / multi-pane (tablet) kerak bo'lsa → **Voyager** yoki deklarativ
    nav graph.
  - iOS'da native back gesture/toolbar integratsiysi chuqurlashsa → nav kutubxonasi qayta ko'riladi.
- `LocalAppGraph` default graph'siz chaqirilsa fail qiladi (hujjatlangan); test/preview'larda aniq graph beriladi.

## Alternatives
- **Koin hozir** — tezyurar wiring, lekin runtime reflection + version grafi + modul boilerplate; hozirgi hajmda
  foydasi yo'q. Koin — tavsiya etilgan upgrade yo'li.
- **Voyager/Decompose hozir** — kuchli, lekin API yuzi va o'rganish narxi; back-stack ehtiyoji kichik.
- **androidx.navigation** — KMP emas, ADR-0002 (Compose Multiplatform) bilan zid.
