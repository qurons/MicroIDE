# feature/catalog — board browser (MI-042 PoC)

Board katalogini ko'rish: qidiruv, ro'yxat, detal (package versiyalari + optionlar) va loyihaga board
tanlash. Offline'ga chidamli — serverga erisholmasa oxirgi cache'langan snapshot'ni ko'rsatadi.

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `Board`/`BoardOption`/`PackageVersion`/`BoardPage` domain | Board.kt | ha |
| `BoardApi` port + `CatalogUnavailableException` | BoardApi.kt | (transport almashtiriladigan) |
| `KtorBoardApi` (ktor-client 3.1.1, CIO + kotlinx-serialization) | KtorBoardApi.kt / BoardDto.kt | ha (6 test, MockEngine) |
| `BoardCache` port + `InMemoryBoardCache` | BoardCache.kt | ha |
| `SqlDelightBoardCache` (core/db `board` jadvali) | SqlDelightBoardCache.kt | ha (4 test, + integration) |
| `BoardRepository` (network + cached fallback) | BoardRepository.kt | ha (6 test) |
| `DemoBoardApi` (backend seed bilan) | DemoBoardApi.kt | dolayin |
| `BoardSelection` (`ProjectDraft` + validatsiya) | BoardSelection.kt | ha (3 test) |
| `BoardConfig` (option editor selection + validation) | BoardConfig.kt | ha (6 test) |
| `BoardBrowserScreen` (search/list/detail/**options editor**/select) | BoardBrowserScreen.kt | qisman (UI) |

## Offline fallback

`BoardRepository.load()` muvaffaqiyatda snapshot`ni `BoardCache`ga yozadi va `CatalogSource.NETWORK` qaytaradi;
`CatalogUnavailableException`da cache'dan filtrlangan ro'yxatni `CatalogSource.CACHE` bilan qaytaradi (UI
"Offline — cached" belgisi); bo'sh cache'da `AppResult.failure(Network/OFFLINE)`.

## Cheklovlar / keyingi qadamlar

- AppGraph production wiring (MI-042fw): `shared/AppGraph` endi `database` (platform `DriverFactory` →
  `SqlDelightBoardCache`) va `boardApiBaseUrl` (→ `KtorBoardApi`) oladi; Android `MainActivity` real driver
  injektlaydi. Hozirgi default demo `DemoBoardApi` (baseUrl berilmasa) — production uchun `boardApiBaseUrl`
  kalibrlash qoldi.
- UI'da board option muharriri va to'liq project-draft integratsiyasi (MI-020 domain kutilmoqda).
- iOS: `KtorBoardApi`/`SqlDelightBoardCache` common + `catalog` iOS **main** compile clean. iOS **test**
  source seti `JdbcSqliteDriver` (JVM-only) tufayli compile bo'lmaydi — bu `feature/sync` bilan bir xil
  repo-wide holat; tekshiruv gate'i android host testlari + `assembleDebug`. `shared` iOS buildi esa
  `feature/usb`dagi `.format()` (JVM-only) tufayli alohida yiqiladi (EPIC07 cheklovi, catalog'ga tegishli emas).
