# MicroIDE backend

Spring Boot 4.1 modular monolith, Java 21 ([ADR-0003](../docs/adr/0003-backend-modular-monolith.md)).

```text
com.microide.backend
  MicroIdeApplication
  shared/web/      ApiPaths (/api/v1), CorrelationIdFilter, ApiExceptionHandler (RFC 9457 Problem Details)
  system/api/      GET /api/v1/system/info
  identity/ project/ catalog/ library/ build/ artifact/ quota/ audit/   — modul paketlari (hali bo'sh)
```

## Profillar

`local` (default), `test`, `staging`, `prod`. Secret'lar faqat environment variable / secrets manager orqali;
`application-*.yml` fayllarida parol yoki kalit bo'lmaydi.

## Buyruqlar

```bash
./gradlew test
./gradlew bootRun                                   # local profil, :8080
SPRING_PROFILES_ACTIVE=prod java -jar build/libs/microide-backend-0.1.0-SNAPSHOT.jar
```

## API standartlari (MI-102, qisman)

- Barcha endpoint'lar `/api/v1` ostida.
- Xato javobi: `application/problem+json` + `correlationId`, `timestamp`; ichki exception matni qaytarilmaydi.
- `X-Correlation-Id`: klientdan 32 hex belgi qabul qilinadi, aks holda server yangisini yaratadi; javobda qaytariladi
  va log MDC'ga yoziladi.

Keyingi: PostgreSQL + Flyway + Testcontainers (MI-101), OpenAPI generation (MI-102).
