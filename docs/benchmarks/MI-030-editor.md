# MI-030 — editor benchmark natijalari

Sana: 2026-12-13 · Harness: `mobile/androidApp/src/benchmark/.../EditorBenchmarkActivity.kt` ·
Qaror: [ADR-0006](../adr/0006-editor-selection.md)

## Muhit va metodika

- **Qurilma:** Android Emulator `Medium_Phone_API_36.1` (x86_64, Android 16 / API 36, 1080×2400, `-gpu host`),
  Windows 11 host. **Real telefon emas** — mutlaq raqamlar real qurilmada boshqacha bo'ladi; engine'lar
  orasidagi nisbat va hajm bilan o'sish xarakteri asosiy natija.
- **Build:** `benchmark` build type — `release` asosida, R8 yoqilgan, `debuggable=false`. (Debug build'da
  Compose bir necha baravar sekin, u o'lchovlar tashlab yuborildi.)
- **Matn:** `SampleSources.generate(n)` — deterministik Arduino/C++ (preprocessor, block/line izoh, string,
  char, hex/float literal, funksiya chaqiruvlari).
- **Har bir engine × hajm uchun** (bir xil `CodeEditorController` contract orqali), warm-up'dan keyin:
  - **Load:** `setDocument()` → ikkinchi kadr chizilguncha (ms).
  - **Scroll:** 60 kadr, har kadrda hujjatning ~1/60 qismiga `scrollToLine` (eng og'ir holat: har kadr yangi joy).
  - **Typing:** hujjat o'rtasiga har kadrda bitta belgi (`replaceText`).
  - Kadr vaqti — `Window.OnFrameMetricsAvailableListener`, `TOTAL_DURATION`. `>33ms` — kamida bitta vsync
    o'tkazib yuborilgan kadrlar soni (emulyatorda odatiy kadr ~17–18 ms).
  - Har bir faza 20 s bilan cheklangan (shuning uchun Compose'da kadrlar soni 60 dan kam).
  - **Heap Δ:** Java + native heap, yuklashdan oldin/keyin (GC sababli shovqinli, manfiy bo'lishi mumkin).
- **Lexer:** `CppLexer` bilan butun hujjatni bir marta to'liq tokenlash vaqti (Sora analyzer'i shuni background
  thread'da bajaradi).

## Natijalar

### Sora Editor 0.24.7 (`AndroidView`, `CppLexer` asosidagi `Language`)

| Qator | Lexer ms | Load ms | Scroll p50/p90/max ms | Scroll >33ms | Typing p50/p90/max ms | Typing >33ms | Heap Δ MB |
|---:|---:|---:|---|---:|---|---:|---:|
| 1 000 | 4.2 | 58 | 29.2 / 37.3 / 54.6 | 17/60 | 29.7 / 38.0 / 55.6 | 18/63 | −2.7 |
| 10 000 | 18.1 | 53 | 40.8 / 50.5 / 69.3 | 38/60 | 30.2 / 42.3 / 56.1 | 26/62 | 8.4 |
| 50 000 | 71.9 | 71 | 31.0 / 37.5 / 48.8 | 19/60 | 26.3 / 35.6 / 48.9 | 13/63 | 15.6 |
| 100 000 | 144.0 | 94 | 30.1 / 35.7 / 38.4 | 13/60 | 28.6 / 46.9 / 66.2 | 25/62 | 36.1 |

Takroriy 3 ta yugurishda 100k qator: load 76–107 ms, scroll p50 30–43 ms, typing p50 27–29 ms, heap 30–36 MB.
Kadr vaqti hujjat hajmiga deyarli bog'liq emas — faqat ko'rinadigan qatorlar chiziladi.

### Compose `BasicTextField` + `HighlightTransformation`

| Qator | Load ms | Scroll p50/p90/max ms | Scroll >33ms | Typing p50/p90/max ms | Typing >33ms | Heap Δ MB |
|---:|---:|---|---:|---|---:|---:|
| 1 000 | 354 | 28.7 / 38.7 / 48.3 | 14/40 | **473 / 518 / 574** | 61/62 | 2.0 |
| 2 500 | 1 731 | 27.1 / 45.5 / 58.4 | 16/40 | **2 394 / 2 521 / 2 813** | 18/18 | 7.6 |
| 5 000 | 4 807 | 24.0 / 47.2 / 65.1 | 19/40 | **8 921 / 9 685 / 9 934** | 5/6 | 25.1 |
| 10 000 | 24 887 | 33.8 / 34.1 / 34.2 | 36/40 | **28 112** (1 kadr) | 2/2 | 38.2 |
| 50 000 | — | — | — | — | — | — |

50 000 qatorda ilova **ANR** bo'ldi ("Input dispatching timed out", main thread 5 s'dan ortiq band) va tizim
jarayonni to'xtatdi. 100 000 o'lchanmadi. 5k va 10k qatorlar gutter tuzatilishidan oldingi yugurishdan
(gutter faqat ko'rinadigan raqamlarni chizadi, natijaga ta'siri ahamiyatsiz — 1k/2.5k qayta o'lchandi va mos keldi).

**Sabab:** har bir tahrirda `BasicTextField` butun matnni qayta layout qiladi va `VisualTransformation`
butun `AnnotatedString`ni qayta quradi — O(hujjat). `DocumentHighlighter` incremental bo'lsa ham (1 qator
o'zgarsa 1 qator qayta lex qilinadi — unit test bilan tasdiqlangan), bottleneck — matn layout'i.

### WebView + CodeMirror 6 / Monaco

O'lchanmadi — faqat desk evaluation (ADR-0006 ga qarang).

## Cheklovlar va keyingi o'lchovlar

- Real Android qurilmada (o'rta segment, masalan 4–6 GB RAM) qayta o'lchash — MI-031 boshlanishida.
- IME (o'zbek lotin/kirill, rus, ingliz), hardware keyboard, selection handle'lar qo'lda tekshirilmagan.
- Sora'da `SimpleAnalyzeManager` har tahrirda butun hujjatni background'da qayta tahlil qiladi:
  100k qatorda ~150 ms highlight kechikishi (UI bloklanmaydi). MI-032'da incremental analyzer
  (`DocumentHighlighter` mantiqi bilan) tavsiya etiladi.
