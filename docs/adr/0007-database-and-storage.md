# ADR-0007 — Ma'lumotlar bazasi va saqlash

**Status:** Accepted (backend) / Proposed (mobile, MI-014) · **Sana:** 2026-12-13

## Context
Metadata (user, project, build job) relyatsion; source snapshot va firmware artifact katta binar fayllar.

## Decision
- **Backend:** PostgreSQL (metadata) + private S3-compatible object storage (source, artifact). DB'da faqat object
  key, SHA-256, size, owner, retention. Migratsiya vositasi MI-101 da tanlanadi (Flyway tavsiya).
- **Mobile:** project source — app-private fayl tizimi (SAF qarori PROJ-OQ-001 ga bog'liq); metadata DB —
  Room KMP va SQLDelight MI-014 PoC'da solishtiriladi. Secret'lar — Android Keystore / iOS Keychain.

## Alternatives
- Source'ni PostgreSQL BYTEA'da saqlash — katta fayllar uchun yomon.
- Faqat fayl tizimi (DB'siz) mobil'da — recent projects va qidiruv uchun noqulay.

## Consequences
- Object storage adapter interfeysi orqali (MI-104); lokal dev uchun emulator.
