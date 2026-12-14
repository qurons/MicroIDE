# feature/catalog — board browser (MI-042 PoC)

Board katalogini ko'rish: qidiruv, ro'yxat, detal (package versiyalari + optionlar) va loyihaga board
tanlash. Offline'ga chidamli — serverga erisholmasa oxirgi cache'langan snapshot'ni ko'rsatadi.

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `Board`/`BoardOption`/`PackageVersion`/`BoardPage` domain | Board.kt | ha |
| `BoardApi` port + `CatalogUnavailableException` | BoardApi.kt | (transport almashtiriladigan) |
| `BoardCache` port + `InMemoryBoardCache` | BoardCache.kt | ha |
| `BoardRepository` (network + cached fallback) | BoardRepository.kt | ha (6 test) |
| `DemoBoardApi` (backend seed bilan) | DemoBoardApi.kt | dolayin |
| `BoardSelection` (`ProjectDraft` + validatsiya) | BoardSelection.kt | ha (3 test) |
| `BoardBrowserScreen` (search/list/detail/select) | BoardBrowserScreen.kt | qisman (UI) |

## Offline fallback

`BoardRepository.load()` muvaffaqiyatda snapshot`ni `BoardCache`ga yozadi va `CatalogSource.NETWORK` qaytaradi;
`CatalogUnavailableException`da cache'dan filtrlangan ro'yxatni `CatalogSource.CACHE` bilan qaytaradi (UI
"Offline — cached" belgisi); bo'sh cache'da `AppResult.failure(Network/OFFLINE)`.

## Cheklovlar / keyingi qadamlar

- Real transport: `BoardApi` Ktor HTTP client (`/api/v1/boards`, MI-041) — hozir `DemoBoardApi`.
- `BoardCache` SQLDelight (core/db) bilan persistensiyasi — hozir in-memory.
- UI'da board option muharriri va to'liq project-draft integratsiyasi (MI-020 domain kutilmoqda).
- iOS: modul common-only va iOS main+test compile bo'ladi; `shared` iOS buildi `feature/usb`dagi `.format()`
  (JVM-only) tufayli alohida holat (EPIC07 cheklovi, MI-042'ga tegishli emas).
