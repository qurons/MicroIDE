# MI-104 — Object storage adapter (PoC & S3 seam)

**Sana:** 2026-12-14 · **Status:** PARTIAL (abstraction + testlangan in-memory reference + real S3/MinIO
adapter (AWS SDK v2) + mobil Ktor client; jonli MinIO round-trip image/egress bo'lsa `-Dmicroide.it.s3=true`) ·
ADR-0007 (object storage qismi)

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

## MI-104-full (2026-12-14) — real adapter + Ktor client

**Backend — `S3ObjectStorageAdapter` (AWS SDK v2 2.60.4, BOM-pinned, `software.amazon.awssdk:s3`):**
`ObjectStorage`'ning to'liq S3/MinIO impl. Semantika `InMemoryObjectStorage` bilan bir xil:
- `ownerId/key` path-style kalit → begona owner `NOT_FOUND` (existence sizmaydi).
- put oldidan expected-checksum solishtirish → `CHECKSUM_MISMATCH`; `mi-sha256` metadata'da saqlanadi,
  get'da qayta tekshiriladi (integrity).
- `S3Presigner` bilan **haqiqiy SigV4 presigned GET URL** — token = URL; `getWithToken` `X-Amz-Date` +
  `X-Amz-Expires` dan muddatni parse qilib, muddat o'tsa `EXPIRED`, aks holda URL'ni GET qiladi (stateless).
- retention = `mi-expires-at` meta; `purgeExpired` `listObjectsV2` sweep bilan eskirganlarni o'chiradi.
- `StorageConfiguration`: default `InMemoryObjectStorage`; `microide.storage.s3.enabled=true` bo'lsa
  S3 (endpoint/region/bucket/access-key/secret-key/path-style) wiring.

**Testlangan (8, `S3ObjectStorageAdapterTest`):** JDK `com.sun.net.httpserver.HttpServer` S3-stub orqali —
**haqiqiy AWS SDK SigV4 request'lar** (chunkedEncodingEnabled(false) bilan raw payload) yuboriladi va response
mapping tekshiriladi: put/get roundtrip+integrity, checksum-mismatch, cross-owner→NOT_FOUND, traversal,
stat(size/sha), presign→SigV4 URL + redeem, expired→EXPIRED, delete. Docker shart emas (macOS'da ishlaydi).

**Jonli MinIO (`S3ObjectStorageMinioIT`):** Testcontainers konteyneri o'rniga **tashqi S3-endpoint**ga ulanadi
(env: `MICROIDE_IT_S3=true`, `MICROIDE_S3_ENDPOINT`/`ACCESS`/`SECRET`/`BUCKET`; secrets repo'da saqlanmaydi).
User'ning lokal MinIO (S3 API `http://localhost:9000`, `admin`)ga qarshi **ijro etildi va o'tdi** — put/get/stat/
exists/delete + real SigV4 presigned GET redeem + cross-owner NOT_FOUND + retention purge (backend 108/108, 0 skipped).

**Production bug (jonli testda ochildi):** `S3Presigner` path-style talab qiladi. `pathStyleAccessEnabled`
bo'lmasa presigned URL `http://bucket.localhost:9000/...` virtual-host'ga uriladi → MinIO **404** qaytaradi.
`StorageConfiguration.s3Presigner` va IT presigner'iga `S3Configuration.builder().pathStyleAccessEnabled(true)`
qo'shildi. (AWS SDK v2 S3 PUT shuningdek `aws-chunked`+CRC32 framing qo'shadi; stub testda
`chunkedEncodingEnabled(false)` ishlatildi — jonli MinIO framing'ni to'g'ri qaytaradi, shuning uchun IT'da kerak emas.)

## Keyingi qadamlar

- MI-114 build API artifact upload/download shu adapter ustida quriladi; MI-140 project source objects.

**Mobil — `KtorProjectApi` (feature/sync, ktor-client 3.1.1):** MI-141 `ProjectApi` portini MI-140
`/api/v1/projects` REST API'siga ulaydi (Bearer token, `list` = projects + har biri uchun source, `push` =
create + source upload; transport/HTTP xato → `SyncUnavailableException`). Testlangan (4, MockEngine): list
mapping, push create+upload oqimi, server-error→offline, Bearer header. **PoC caveat:** backend UUID id
beradi (`push` server-id qaytaradi) va monotonic version ustuni yo'q (`version` = `updatedAt` hash proxy) →
to'liq MI-141 transporti uchun client-id↔server-id mapping + backend version ustuni kerak.
