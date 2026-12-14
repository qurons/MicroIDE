# MI-101 — PostgreSQL + Flyway + Testcontainers (PoC & migration policy)

**Sana:** 2026-12-14 · **Status:** DONE (backend lokal DB integratsiyasi) · ADR-0007 (backend qismi)

## Tanlov

- **PostgreSQL 17** — asosiy OLTP bazasi (TAD §11, ADR-0007).
- **Flyway** (Liquibase emas) — versiyalangan SQL migratsiyalar, `V<n>__<desc>.sql` naming, Spring Boot
  BOM-managed (`spring-boot-starter-flyway`, `flyway-database-postgresql`). Sabab: oddiy, SQL-first, CI'da
  arzon tekshirish; Liquibase XML/YAML DSL kerak emas.
- **Testcontainers** (`testcontainers-postgresql`, `testcontainers-junit-jupiter`) — real Postgres konteynerida
  integration test. Spring Boot 4 BOM Testcontainers **2.x** ishlatadi; 2.x'da modullar `testcontainers-`
  prefiksi bilan qayta nomlangan va `org.testcontainers.postgresql.PostgreSQLContainer` (generik emas)
  tavsiya etiladi (`org.testcontainers.containers.PostgreSQLContainer` deprecate).

## Migration policy

1. Barcha DDL `backend/src/main/resources/db/migration/` da, `V<n>__<tavsif>.sql` (n=1,2,3...).
2. **Baseline:** `V1__baseline.sql` — bo'sh DB'ga birinchi sxema.
3. **Bajarilgan migratsiyani O'ZGARTIRMANG** — har o'zgarish yangi `V<n+1>` fayl. Immutable tarix.
4. **Tegishli (destructive) o'zgarishlar** uchun `V<n>__<desc>.sql` ichida oldinga-only SQL; kerak bo'lsa
   undo uchun alohida `U<n>__<desc>.sql` (Flyway undo, faqat `cleanDisabled=false`/maxsus rejimda).
5. **Tartib:** avval `flyway validate`/`migrate` CI'da fresh + mavjud DB ustida; keyin deploy.
6. **Ushbu PoC scope:** `project` jadvali (MI-140 uchun boshlang'ich). Identity/build/artifact jadvallari
   MI-103/110/104 da yangi `V<n>` sifatida qo'shiladi.
7. **Secret'siz config:** `spring.datasource.*` env orqali (`DB_URL/DB_USER/DB_PASSWORD`), Git'da yo'q (MI-151).

## Test strategiyasi

- `DatabaseMigrationTest` (`@SpringBootTest(webEnvironment=NONE)` + `@Testcontainers` +
  `@ServiceConnection PostgreSQLContainer`): fresh konteynerda Flyway `V1` qo'llanganini
  (`flyway_schema_history`) va `project` jadvali CRUD uchun yaroqli ekanini tekshiradi.
- `test` profili DataSource/Flyway autoconfig'ni **exclude** qiladi (`application-test.yml`), shuning uchun
  web testlar (MI-100/102) DB talab qilmaydi. DB testi `spring.autoconfigure.exclude=` (bo'sh) bilan
  exclusion'ni bekor qilib, konteynerga ulanadi.
- Spring Boot 4 autoconfig FQN'lari yangi paketlarda:
  `org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration`,
  `org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration`.

## Muhit cheklovi (halol qayd)

- Docker Desktop yoqilgan, lekin **Docker Hub registry'ga chiqish yo'q** (`no route to host`). Shuning uchun:
  - `postgres:17-alpine` lokal'da oldindan tortilgan (Testcontainers uni qayta tortmaydi).
  - Ryuk (resurs-reaper) image tortib bo'lmagani uchun `src/test/resources/testcontainers.properties`da
    `ryuk.disabled=true`. Konteyner baribir JUnit `@Container` lifecycle bilan to'xtatiladi (tekshirildi:
    testdan keyin postgres container qolmadi).
- CI/ochiq muhitda ryuk yoqiladi va image avtomatik tortiladi — test kodi o'zgarmaydi.

## Ishga tushirish

```bash
cd backend
./gradlew test          # 13/13: ApiFoundation(8) + CorrelationIds(3) + DatabaseMigration(2)
# Lokal ilova uchun Postgres: infra/docker-compose (MI-101), keyin ./gradlew bootRun
```
