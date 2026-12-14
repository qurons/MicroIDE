# feature/sync — mobile project sync (MI-141)

Ikki tomonlama (two-way) loyiha sinxronizatsiyasi: lokal tahrirlash ↔ server (MI-140 CRUD), client-id↔server-id
mapping (`remoteId`), backend monotonic `version` bilan ziddiyat (conflict) aniqlash va user tanlovi.

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `ProjectApi` port (server, create + in-place update) | Ports.kt | ha (fake + Ktor) |
| `KtorProjectApi` (Ktor 3.1.1, MI-140 `/api/v1/projects`) | KtorProjectApi.kt | ha (5 test, MockEngine) |
| `LocalProjectStore` + `InMemoryLocalProjectStore` | Ports.kt | ha |
| `SqlDelightLocalProjectStore` (`core/db` `local_project` + `remote_id`) | SqlDelightLocalProjectStore.kt | ha (5 test, SQLite) |
| `ProjectSyncEngine` (client-id↔server-id + base-version conflict detection) | ProjectSyncEngine.kt | ha (9 test) |
| `SyncState`/`SyncConflict`/`ConflictResolution` | SyncModels.kt | ha |

## Sinxronizatsiya mantiqi

Har proyekt uchun `LocalEntry.remoteId` (server UUID) va `LocalEntry.baseVersion` (oxirgi kelishilgan monotonic
server versiyasi) ↔ remote `version`:
- yangi lokal proyekt (`remoteId == null`, `dirty`) → `POST /projects` + `POST /{id}/source`, server UUID `remoteId`da saqlanadi, lokal `id` o'zgarmaydi
- mavjud proyektda faqat local o'zgargan (`dirty`) → `PUT /projects/{remoteId}` + `POST /{remoteId}/source` (duplikat yaratmasdan in-place yangilash)
- faqat remote o'zgargan (`version != baseVersion`) → **pull** (lokal `id` va `remoteId` saqlanadi)
- ikkalasi o'zgargan → **`SyncConflict`**, hech qaysi versiya avtomatik yozilmaydi; `resolveConflict(KEEP_LOCAL | KEEP_REMOTE)`
- server unreachable → `SyncState.Offline`, keyin `sync()` qayta urinish (retry)

## Cheklovlar / keyingi qadamlar

- UI (project ro'yxati + conflict dialog) `SPEC-PROJ-001` tasdiqlangach MI-020/MI-022 bilan.
- `AppGraph.projectSyncEngine(bearerToken)` SQLDelight `localProjectStore` + `KtorProjectApi` ni ulaydi; token auth UI (MI-103) tayyor bo'lgach ulanadi.

## MI-021 — SQLDelight local store

`SqlDelightLocalProjectStore` (`core/db` `local_project` jadvali, `db.local_projectQueries`, schema v4 `remote_id` bilan) MI-141
`LocalProjectStore` portini haqiqiy saqlash bilan ta'minlaydi: CRUD + reopen'da saqlanish + `remoteId` saqlanishi + `replaceAll`
(bitta `db.transaction {}` = atomic). Testlar real JVM SQLite (`JdbcSqliteDriver`) ustida yuguradi.
