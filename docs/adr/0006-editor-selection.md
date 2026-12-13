# ADR-0006 — Code editor komponenti

**Status:** Accepted (Android: Sora Editor; iOS — keyinroq alohida ADR) · **Sana:** 2026-12-13 · MI-030 PoC asosida

## Context
Editor — eng ko'p ishlatiladigan va eng murakkab UI komponenti. Talablar: C/C++ highlighting, katta fayl
(10k/50k/100k qator, TAD §7.2), IME/hardware keyboard, undo/redo, find/replace, Android + kelajakda iOS,
litsenziya. Feature kodi faqat `CodeEditorController` interfeysi orqali ishlaydi (TAD §4.5).

## PoC (MI-030)
`mobile/feature/editor` — ikkita engine bir xil contract (`CodeEditorController`) orqali, umumiy
`CppLexer` + incremental `DocumentHighlighter` + `EditHistory` bilan. Ilovada **Editor Lab** ekrani
(Home → Code Editor) va `benchmark` build type'da `EditorBenchmarkActivity`.
To'liq raqamlar: [docs/benchmarks/MI-030-editor.md](../benchmarks/MI-030-editor.md) (emulyator, R8 build).

| Mezon | Sora Editor 0.24.7 | Compose `BasicTextField` + highlighter | WebView + CodeMirror 6 |
|---|---|---|---|
| Typing (hujjat o'rtasi) | ~27–30 ms p50, **100k qatorda ham** | 1k: **473 ms**, 5k: 8.9 s, 50k: **ANR** | o'lchanmadi |
| Scroll | ~30 ms p50, hajmga bog'liq emas | 1k–5k: ~25–29 ms p50 | o'lchanmadi |
| Load 100k qator | 76–107 ms | 10k: 24.9 s; 50k: ANR | o'lchanmadi |
| Xotira 100k | +30–36 MB | 10k: +38 MB | — |
| O'sish | O(ko'rinadigan qatorlar) | O(hujjat) har tahrirda | CM6 virtual viewport (desk) |
| iOS | **Yo'q** (Android View) | Ha (KMP) | Ha (WKWebView) |
| Litsenziya | LGPL-2.1 | Apache-2.0 | MIT |
| APK hajmi | AAR ~0.8 MB | 0 | bundle JS + bridge |
| IME/hardware kbd | Android `InputConnection` (qo'lda tekshirilmagan) | platform | WebView IME — ma'lum muammolar |

## Decision

1. **Android (MI-031/032): Sora Editor** `CodeEditorController` adapteri ortida. Bu PoC'dagi yagona nomzod
   bo'lib, 10k/50k/100k qatorli fayllarda interaktiv qoladi.
2. **Compose `BasicTextField` production editor sifatida rad etiladi.** Har tahrirda butun matn layout'i va
   `AnnotatedString` qayta quriladi; 1k qatorda ham typing latency ~0.5 s. Umumiy `CppLexer`,
   `DocumentHighlighter`, `EditHistory` va `CodeEditorController` qayta ishlatiladi.
3. **iOS: qaror kechiktiriladi** (ADR-0001 — Android-first). Variantlar: (a) WKWebView + CodeMirror 6
   (`CodeEditorController` bridge orqali), (b) o'zimizning virtualizatsiyalangan Compose editor (qatorma-qator
   `LazyColumn` + o'z text input). iOS ish boshlanishida alohida PoC va ADR. Hozircha iOS build'da Editor Lab
   faqat Compose engine'ni ko'rsatadi (kichik fayllar uchun).

## Consequences

- **LGPL-2.1 majburiyatlari (Sora):** kutubxona alohida AAR sifatida dinamik ulanadi va o'zgartirilmaydi;
  R8 Sora klasslarini obfuskatsiya qilmaydi (`proguard-rules.pro`: `-keep class io.github.rosemoe.sora.**`)
  — foydalanuvchi uni almashtira olishi uchun. Release'da: "Open source licenses" ekranida LGPL-2.1 matni,
  Sora versiyasi va manba havolasi (https://github.com/Rosemoe/sora-editor). Sora'ni fork/patch qilsak —
  o'zgartirilgan manba ham e'lon qilinadi. **Release'dan oldin yuridik ko'rib chiqish talab qilinadi** (MI-043/154).
- Sora 0.24.7 AAR metadata `compileSdk >= 37` talab qiladi → mobil `compileSdk` 37 ga ko'tarildi
  (`targetSdk` 36 da qoladi). Sora `kotlin.Cloneable$DefaultImpls`ga havola qiladi — R8 uchun aniq `-dontwarn`.
- Editor `AndroidView` ichida: Compose theme → `EditorColorScheme` adapteri (`SoraEditorController.applyTheme`),
  lifecycle'da `release()` majburiy (`onRelease`).
- Sora `SimpleAnalyzeManager` butun hujjatni har tahrirda background'da qayta tahlil qiladi (100k: ~150 ms
  highlight kechikishi). MI-032: incremental analyzer.
- **Ochiq (MI-031 boshida):** real qurilmada o'lchov; IME (o'zbek lotin/kirill, rus, ingliz) va hardware
  keyboard qo'lda tekshiruvi; screen rotate/recreate.

## Alternatives
- **Compose `BasicTextField`** — yuqoriga qarang (rad etildi, performance).
- **WebView + CodeMirror 6 / Monaco** — Android'da ham ishlaydi, lekin JS bridge, IME bilan ma'lum muammolar,
  offline bundle va xotira. Android uchun Sora'dan ustunligi faqat iOS bilan umumiylik; iOS PoC'da qayta ko'riladi.
