# MicroIDE backend

Spring Boot 4.1 modular monolith, Java 21 ([ADR-0003](../docs/adr/0003-backend-modular-monolith.md)).

```text
com.microide.backend
  MicroIdeApplication
  shared/          ApiPaths (/api/v1), CorrelationIdFilter, ApiExceptionHandler (RFC 9457), BuildMetrics
  system/          GET /api/v1/system/info, OpenAPI spec, AdminDashboardController
  auth/            PBKDF2 user accounts, HS256 JWT + OIDC RS256 JWKS, rotating refresh tokens, AuthFilter
  project/         Project CRUD, multi-file ZIP source upload/download, immutable version snapshots
  catalog/         Curated 18-board catalog API (/api/v1/boards, /api/v1/packages)
  library/         Curated library registry & SemVer dependency resolver (/api/v1/libraries)
  build/           Build API (/api/v1/builds, /builds/sources), BuildPipeline, ArduinoCliCompiler, worker runner
  queue/           PostgreSQL SKIP LOCKED JobQueue with leases, heartbeats, cancellation & dead-lettering
  storage/         S3-compatible ObjectStorage (AWS SDK v2) with SHA-256 integrity & retention sweeper
  quota/ audit/    Fixed-window RateLimitFilter (429) & structured AuditLogger
```

## Profillar

`local` (default), `test`, `staging`, `prod`, va `worker` (ajratilgan kompilyator konteyneri — `MICROIDE_JWT_SECRET` olmaydi). Secret'lar faqat environment variable orqali beriladi.

## Buyruqlar

```bash
./gradlew test
./gradlew bootRun                                   # local profil, :8080
SPRING_PROFILES_ACTIVE=prod java -jar build/libs/microide-backend-0.1.0-SNAPSHOT.jar
```

## API standartlari (MI-102)

- Barcha endpoint'lar `/api/v1` ostida, OpenAPI 3.1 sxemasi `/api/v1/system/openapi` da.
- Xato javobi: `application/problem+json` + `correlationId`, `timestamp`; ichki exception matni qaytarilmaydi.
- `X-Correlation-Id`: klientdan 32 hex belgi qabul qilinadi, aks holda server yangisini yaratadi; javobda qaytariladi
  va log MDC'ga yoziladi.
