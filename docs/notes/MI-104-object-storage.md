# MI-104 — Object storage adapter (PoC & S3 seam)

**Sana:** 2026-12-14 · **Status:** PARTIAL (abstraction + testlangan in-memory reference; real S3/MinIO
integration CI'ga qoldirildi) · ADR-0007 (object storage qismi)

## Maqsad

Build artifact'lari va import/eksport arxivlarini saqlash uchun S3-compatible **abstraction** (TAD §11,
MI-104). Qabul mezonlari: private storage ishlaydi; unauthorized user artifact ololmaydi; checksum
tekshiriladi; presigned URL; retention policy.

## Nima qilindi

`backend/.../storage`:
- `ObjectStorage` interface — `put/get/stat/exists/delete/presignGet/getWithToken/purgeExpired`.
- `InMemoryObjectStorage` — reference impl, yuqoridagi SEMANTIKANI to'liq bajaradi (owner-namespaced
  private buckets, SHA-256 integrity + expected-checksum, presigned token + expiry, retention + purge).
- `ObjectKey` — path-traversal/illegal-char validatsiyasi (MI-023/150 bilan bir xil xavfsizlik pozitsiyasi).
- `Checksums` — SHA-256 hex + xavfsiz taqqoslash.
- `StoredObject` / `PresignedUrl` / `StorageException(Kind)`.

## Xavfsizlik modeli

- Har obyekt `ownerId` namespace'ida (`ownerId/key`). Boshqa egalarning kaliti `NOT_FOUND` qaytadi
  (**mavjudlik sizib chiqmaydi**) → "unauthorized user artifact ololmaydi" (test: `otherOwnerCannotReadOrDelete`).
- Presigned URL = qisqa muddatli token; bearer token bilan o'qiydi, muddat o'tgach `EXPIRED`.
- Retention = `expiresAt`; `purgeExpired(now)` eskirganlarni o'chiradi.

## Testlangan (macOS, backend 20/20)

`InMemoryObjectStorageTest` (7): put/get roundtrip + sha256; expected-checksum mismatch → CHECKSUM_MISMATCH;
to'g'ri checksum qabul; cross-owner read/delete → NOT_FOUND; path traversal rad; presigned token + expiry +
bogus; retention purge.

## Real S3/MinIO adapter — nega hozircha seam

- Testcontainers/MinIO **bu muhitda ishlamaydi**: Docker Hub registry'ga chiqish yo'q va
  `minio/minio` image lokal'da yo'q (`pull access denied`). Postgres (MI-101) oldindan tortilgan edi; MinIO yo'q.
- Shuning uchun `S3ObjectStorageAdapter` (AWS SDK v2 `S3Client`) **interface'ga ulanadigan seam** sifatida
  qoldirildi; `ObjectStorage` shartnomasi (yuqoridagi testlar) unga yo'l ko'rsatadi.
- Real adapter CI'da (MinIO image bilan) quyidagilarni tekshiradi: `putObject` SSE, `getObject` presigned
  (`S3Presigner`), server-side checksum (`x-amz-checksum-sha256`), bucket lifecycle (retention), IAM
  prefix-scoped policy (owner isolation). AWS SDK v2 Spring Boot BOM'da yo'q → MI-104-full'da
  `libs.versions.toml`ga pinlanadi (ixtiro qilinmaydi).

## Keyingi qadamlar

- `S3ObjectStorageAdapter` + Testcontainers `MinIOContainer` integration testi (image/egress bor muhitda).
- MI-114 build API artifact upload/download shu adapter ustida quriladi; MI-140 project source objects.
