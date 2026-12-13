# ADR-0005 — Hybrid build

**Status:** Accepted · **Sana:** 2026-12-13

## Context
Android'da Arduino/ESP32 toolchain'ni ishga tushirish texnik va litsenziya jihatdan tasdiqlanmagan. Cloud build
esa hamma platformada ishlaydi.

## Decision
Local va cloud build bitta `BuildInput → BuildOutput` contract'ini ishlatadi (TAD §8.1). MVP'da faqat cloud
adapter amalga oshiriladi; local adapter PoC natijasidan keyin qo'shiladi.

## Alternatives
- Faqat cloud — offline build imkonsiz.
- Faqat local — iOS va ko'p board'lar uchun imkonsiz.

## Consequences
- Build orchestration commonMain'da `BuildAdapter` interfeysi orqali; UI adapter turini bilmaydi.
