# feature/files — project file explorer (MI-022 PoC)

Loyiha fayllar darajachi: tree, yangi fayl/papka, nom almashtirish, o'chirish, ochish/saqlash, path-traversal
himoyasi.

## Qatlam

| Qism | Joylashuv | Testlangan |
|---|---|---|
| `FilePath` validatsiya (traversal guard) | FilePath.kt | ha |
| `FileError`/`FileResult` typed natija | FileError.kt / FileResult.kt | ha |
| `ProjectFileStore` + `InMemoryProjectFileStore` | ProjectFileStore.kt | ha (8 test) |
| `FileExplorerScreen` | FileExplorerScreen.kt | qisman (UI) |

## Xavfsizlik

Har `FilePath.of()` absolute (`/`), `..`, `.`, bo'sh/illegal segment va uzunlik/chiqindlikni rad etadi →
`TRAVERSAL`/`INVALID_PATH`. Store operatsiyalari `FileResult` bilan typed xato qaytaradi (UI banner ko'rsatadi).

## Cheklovlar / keyingi qadamlar

- Haqiqiy fayl tizimi (app-private dir yoki SAF) — MI-021 PROJ-OQ-001 qarovi; hozircha in-memory virtual FS.
- Editor bilan ochib-saqlash (MI-031) — `FileExplorerScreen` tanlangan faylni `CodeEditorController`ga beradi.
- Device sinovi (IMK, katta tree) — MI-155.
