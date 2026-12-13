# ADR-0004 — Build worker alohida, izolyatsiyalangan deployable

**Status:** Accepted · **Sana:** 2026-12-13

## Context
Foydalanuvchi kodi, kutubxonalar va compiler — ishonchsiz kod. API JVM ichida bajarilsa, butun backend va
secret'lar xavf ostida.

## Decision
Build alohida worker process/container'da: non-root, read-only base image, CPU/memory/PID/disk/vaqt limitlari,
default-deny egress, ephemeral workspace, secret'larsiz, image digest bilan pin. API faqat job yaratadi va
natijani o'qiydi.

## Alternatives
- API ichida `ProcessBuilder` — rad etildi (TAD §1.2).
- gVisor / Kata / alohida VM — xavf modeliga qarab qo'shimcha qatlam sifatida baholanadi (MI-152).

## Consequences
- Queue/lease mexanizmi kerak (MI-113, ochiq masala #4).
- Worker image'lari va toolchain versiyalari alohida versiyalanadi.
