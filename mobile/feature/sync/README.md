# feature/sync — mobile project sync (MI-141 PoC)

Ikki tomonlama (two-way) loyiha sinxronizatsiyasi: lokal tahrirlash ↔ server (MI-140 CRUD), ziddiyat
(conflict) aniqlash va user tanlovi.

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `ProjectApi` port (server) | Ports.kt | ha (fake) |
| `LocalProjectStore` + `InMemoryLocalProjectStore` | Ports.kt | ha |
| `ProjectSyncEngine` (base-version conflict detection) | ProjectSyncEngine.kt | ha (7 test) |
| `SyncState`/`SyncConflict`/`ConflictResolution` | SyncModels.kt | ha |

## Sinxronizatsiya mantiqi

Har proyekt uchun `LocalEntry.baseVersion` (oxirgi kelishilgan) ↔ remote `version`:
- faqat local o'zgargan (`dirty`) → **push**
- faqat remote o'zgargan (`version != base`) → **pull**
- ikkalasi o'zgargan → **`SyncConflict`**, hech qaysi versiya avtomatik yozilmaydi; `resolveConflict(KEEP_LOCAL | KEEP_REMOTE)`.
- server unreachable → `SyncState.Offline`, keyin `sync()` qayta urinish (retry).

## Cheklovlar / keyingi qadamlar

- Real HTTP transport (Ktor) MI-140'ga; hozircha `ProjectApi` port + fake/test.
- `LocalProjectStore` production impl = SQLDelight (`core/db`, MI-014/021).
- UI (project ro'yxati + conflict dialog) MI-022 bilan.
