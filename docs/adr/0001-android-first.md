# ADR-0001 — Android-first, iOS keyinroq

**Status:** Accepted · **Sana:** 2026-12-13

## Context
Mahsulotning asosiy qiymati — telefon orqali mikrokontrollerga firmware yuklash va Serial Monitor. Bu USB Host
(OTG) va serial transportga bog'liq. Android USB Host API ochiq; iOS'da umumiy USB-serial qurilmalarga kirish
MFi/ExternalAccessory cheklovlari bilan amalda yopiq.

## Decision
Birinchi professional release faqat Android uchun. iOS target kod bazasida skeleton sifatida saqlanadi (shared
domain/UI), lekin USB upload iOS'da real qurilmada tasdiqlanmaguncha e'lon qilinmaydi.

## Alternatives
- Bir vaqtda Android + iOS — USB cheklovi sababli iOS'da asosiy vertical slice ishlamaydi.
- Faqat Android native (KMPsiz) — iOS'ga keyin o'tishda domain/UI qayta yoziladi.

## Consequences
- Platformaga xos USB/permission kodi `androidMain`/`:androidApp`da, umumiy contract `commonMain`da.
- iOS uchun cloud build + editor + project management kelajakda ishlatilishi mumkin.
