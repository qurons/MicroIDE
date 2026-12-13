# ADR-0006 — Code editor komponenti

**Status:** Proposed — MI-030 PoC natijasi kutilmoqda · **Sana:** 2026-12-13

## Context
Editor — eng ko'p ishlatiladigan va eng murakkab UI komponenti. Talablar: C/C++ highlighting, katta fayl
(10k/50k/100k qator), IME/hardware keyboard, undo/redo, find/replace, Android + kelajakda iOS, litsenziya.

## Nomzodlar (PoC'da o'lchanadi)
1. **Sora Editor** (Android View, LGPL-2.1) — Android'da yetuk, TextMate/tree-sitter; iOS yo'q, LGPL talablari.
2. **Compose `BasicTextField` + o'z highlighter** — to'liq KMP, lekin katta faylda performance xavfi.
3. **WebView + CodeMirror 6 / Monaco** — har ikki platformada ishlaydi; IME va bridge murakkabligi.

## Decision
Hali qabul qilinmagan. Feature kodi faqat `CodeEditorController` interfeysi orqali ishlaydi (TAD §4.5), shuning
uchun tanlov kechiktirilsa ham boshqa modullar bloklanmaydi.

## O'lchov mezonlari
Typing latency, 50k qatorli faylda scroll FPS, xotira, IME (o'zbek/rus/ingliz klaviatura), hardware keyboard,
litsenziya, iOS imkoniyati.
