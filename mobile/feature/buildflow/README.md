# feature/build — mobile build workflow (MI-118 PoC)

Bulut build oqimi: board tanlash → MI-114 Build API'ga so'rov → status/log kuzatish → artifact yuklab olish →
MI-123 uploader registry orqali flash plan. UI `BuildWorkflow` holatlarini ko'rsatadi (submitting/running/
succeeded/failed/cancelled/offline).

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `BuildApi` port (MI-114 client contract) | api | ha (fake bilan) |
| `BuildWorkflow` state machine | workflow | ha (4 test) |
| `InMemoryBuildApi` demo | api | — (simulyatsiya) |
| `BuildScreen` | ui | qisman (UI) |

## Dizayn

`BuildWorkflow` faqat `BuildApi` portiga bog'liq → transport almashtiriladigan (real Ktor HTTP client yoki
demo/fake). Artifact `FirmwareArtifact`ga aylanadi va `UploaderRegistry.resolve()` (MI-123) board→uploader
planini qaytaradi (esp32→Espressif, uno→STK500, unknown→unsupported). App shell (`AppGraph`) workflow'ni
ekranga injekte qiladi (MI-012 DI).

## Cheklovlar / keyingi qadamlar

- Real HTTP transport (Ktor) MI-114 API'ga ulanish + auth (MI-103) — hozircha `InMemoryBuildApi` demo.
- Polling o'rniga SSE log streaming — MI-115.
- Qurilmada build→download→upload to'liq oqim sinovi — MI-155.
