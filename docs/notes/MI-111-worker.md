# MI-111 — Arduino CLI build worker (PoC notes)

**Sana:** 2026-12-14 · **Status:** PARTIAL (worker orchestration + compiler seam testlangan; real arduino-cli +
Docker image CI/hardware'ga qoldirildi) · TAD §8/§9, ADR-0004 (worker isolation), ADR-0005 (hybrid build)

## Maqsad

Cloud build pipeline'ning worker qismi: MI-113 `JobQueue`'dan job oladi, MI-110 `Build` state machine'ni
yurgizadi, `arduino-cli compile` orqali firmware quradi, log + artifact chiqaradi, natijani MI-104
`ObjectStorage`ga saqlaydi.

## Arxitektura (`backend/build/worker`)

- `Compiler` port — `compile(CompileRequest, Consumer<String> logSink) → CompileOutcome`. Worker faqat shu
  interfeysga bog'liq (toolchain almashtirish oson, test fake bilan).
- `BuildWorker.processOnce(now, lease)` — claim → heartbeat → `Build.create().apply(START)` → compile →
  SUCCEED (artifact `ObjectStorage.put`, `queue.complete`) yoki FAIL (`queue.fail` → retry/dead-letter).
  Payload `BuildJobSpec.parse` (`ownerId|boardFqbn|sourceRef`).
- `ArduinoCliCompiler` — `buildCommand(req, outDir)` **pure** (`arduino-cli compile --fqbn … --build-path …
  --warnings all --clean <src>`), ProcessBuilder + log streaming + `.bin` topish (`compile()` yo'li).
- `FakeCompiler` — deterministik test double.

## Toolchain pin (immutable)

- `arduino-cli` versiyasi **kodda emas**, build-worker konteyner image tag'i orqali pinlanadi
  (`build-worker/` Dockerfile: `arduino-cli` ma'lum versiyasi + board platform'lari, masalan ESP32 core).
- ADR-0004: worker alohida, izolyatsiyalangan deployable; MI-112 non-root + resource limit + ephemeral
  workspace + egress restriction + timeout + cleanup qo'shadi.

## Testlangan (macOS, backend 47/47)

`BuildWorkerTest` (4): muvaffaqiyatli build → job SUCCEEDED + artifact `ObjectStorage`da + log; fail → build
FAILED + job requeued (retry); invalid payload → reject (compiler chaqirilmaydi, job fail); bo'sh queue →
empty. `ArduinoCliCompilerTest` (1): `buildCommand` fqbn/output-dir/flags.

## Nega real compile bu muhitda yo'q (halol qayd)

- `arduino-cli` o'rnatilmagan va Docker Hub registry'ga chiqish yo'q → worker image tortib/sample firmware
  qurib bo'lmaydi. Shuning uchun `Process` yo'li (compile) va Docker image testlanmagan; ular MI-112/MI-116
  (Uno cloud build) da egress bor CI'da tekshiriladi.
- Worker orchestration (claim/lease/retry/dead-letter/artifact/state machine) esa `FakeCompiler` bilan to'liq
  qoplangan — bu MI-111'ning asosiy xavfsiz/ arxitektura qismi.

## Keyingi qadamlar

- `build-worker/` Dockerfile (arduino-cli pinned, non-root, read-only FS) + MI-112 isolation tests.
- Worker main loop (`while(running) processOnce`) + graceful shutdown + health.
- MI-116 Uno cloud build, MI-117 ESP32-S3 cloud build shu worker ustida.
