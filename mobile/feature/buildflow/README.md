# feature/build — mobile build workflow (MI-118 / MI-115)

Bulut build oqimi: board tanlash → MI-114/MI-115 Build REST + SSE API'ga so'rov → status + incremental SSE
log kuzatish (`Last-Event-ID` resume va client-side deduplication) → artifact yuklab olish (`/artifact/download`) →
MI-123 uploader registry orqali flash plan. UI `BuildWorkflow` holatlarini ko'rsatadi (submitting/running/
succeeded/failed/cancelled/offline).

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `BuildApi` port (MI-114/MI-115 client contract) | api | ha (fake + Ktor) |
| `KtorBuildApi` (Ktor 3.1.1, Bearer JWT, REST + SSE `/logs/stream` + `/artifact/download`) | api | ha (4 test, MockEngine) |
| `SseEventParser` (pure SSE `id:`/`data:` parser + `afterSeq` deduplication) | api | ha (4 test) |
| `BuildWorkflow` state machine (incremental logs + mid-build offline handling) | workflow | ha (6 test) |
| `InMemoryBuildApi` demo | api | — (simulyatsiya) |
| `BuildScreen` | ui | qisman (UI) |

## Dizayn

`BuildWorkflow` faqat `BuildApi` portiga bog'liq → transport almashtiriladigan (`KtorBuildApi` jonli backend
uchun yoki `InMemoryBuildApi` offline demo/test uchun). Artifact `FirmwareArtifact`ga aylanadi va
`UploaderRegistry.resolve()` (MI-123) board→uploader planini qaytaradi (esp32→Espressif, uno→STK500,
unknown→unsupported). `AppGraph.buildWorkflow(bearerToken)` Ktor transportini ulaydi (MI-012 DI).

## Cheklovlar / keyingi qadamlar

- Auth token storage (MI-150) va login UI (MI-103) qo'shilgach `BuildScreen` `AppGraph.buildWorkflow(bearerToken)` ga o'tadi.
- Qurilmada build→download→upload to'liq oqim sinovi — MI-155.
