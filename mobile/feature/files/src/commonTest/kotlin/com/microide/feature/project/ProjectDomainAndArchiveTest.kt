package com.microide.feature.project

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.StorageKind
import com.microide.core.common.security.ZipLimits
import com.microide.feature.files.FilePath
import com.microide.feature.files.FileResult
import com.microide.feature.files.InMemoryProjectFileStore
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * MI-020 / MI-023 / MI-024 tests mapped to SPEC-PROJ-001 v1.0 APPROVED:
 * PROJ-FR-001, PROJ-FR-002, PROJ-FR-003, PROJ-FR-008, PROJ-FR-010, PROJ-FR-011,
 * PROJ-BR-001, PROJ-BR-002, PROJ-BR-004, ZIP import/export & path traversal, and templates.
 */
class ProjectDomainAndArchiveTest {

    @Test
    fun nameValidationEnforcesProjBr001AndProjBr002() {
        assertIs<AppResult.Success<String>>(ProjectNameValidator.validate("  Smart Thermostat  "))
        assertEquals("Smart Thermostat", (ProjectNameValidator.validate("  Smart Thermostat  ") as AppResult.Success).value)

        // Empty / whitespace / too long (PROJ-BR-001)
        assertIs<AppResult.Failure>(ProjectNameValidator.validate(""))
        assertIs<AppResult.Failure>(ProjectNameValidator.validate("   "))
        assertIs<AppResult.Failure>(ProjectNameValidator.validate("a".repeat(81)))

        // Path separators and reserved names (PROJ-BR-002)
        for (bad in listOf("a/b", "a\\b", "foo:bar", "..", ".", "CON", "nul.txt", "COM1")) {
            assertIs<AppResult.Failure>(ProjectNameValidator.validate(bad), "expected failure for '$bad'")
        }
    }

    @Test
    fun repositoryCreatesOpensListsRecentAndValidatesManifestSchema() {
        val repo = InMemoryProjectRepository()
        val p1 = assertIs<AppResult.Success<Project>>(repo.create("p1", "Alpha", "arduino:avr:uno", null, 100L)).value
        val p2 = assertIs<AppResult.Success<Project>>(repo.create("p2", "Beta", "esp32:esp32:esp32s3", null, 200L)).value

        // PROJ-FR-002: versioned manifest created
        assertEquals(ProjectManifest.CURRENT_SCHEMA_VERSION, p1.manifest.schemaVersion)
        assertEquals(listOf("p2", "p1"), repo.listRecent().map { it.id })

        // PROJ-FR-003 / PROJ-FR-010: opening p1 moves it to top of recent list
        assertIs<AppResult.Success<Project>>(repo.open("p1", 500L))
        assertEquals(listOf("p1", "p2"), repo.listRecent().map { it.id })

        // PROJ-BR-004: duplicate id rejected; mutating projectId on manifest rejected
        assertIs<AppResult.Failure>(repo.create("p1", "Dup", null, null, 600L))
        assertIs<AppResult.Failure>(repo.updateManifest("p1", p2.manifest, 700L))

        // PROJ-FR-011: unsupported schemaVersion rejected cleanly
        val badSchema = ProjectManifest.decodeAndValidate("""{"schemaVersion":99,"projectId":"p1","name":"Alpha"}""")
        assertIs<AppResult.Failure>(badSchema)
        assertEquals("validation.proj_fr_011_unsupported_schema", badSchema.error.code)
    }

    @Test
    fun templateInstantiationPopulatesFilesAndChecksBoardCompatibility() {
        val repo = InMemoryProjectRepository()
        val store = InMemoryProjectFileStore()

        // ESP32-S3 template rejects AVR board
        assertFalse(ProjectTemplates.Esp32S3Starter.isCompatibleWith("arduino:avr:uno"))
        val incompatible = ProjectTemplates.instantiate(
            repo, store, ProjectTemplates.Esp32S3Starter, "p-bad", "Bad", "arduino:avr:uno", 10L,
        )
        assertIs<AppResult.Failure>(incompatible)

        // Compatible board creates project + manifest + template files
        val ok = ProjectTemplates.instantiate(
            repo, store, ProjectTemplates.Esp32S3Starter, "p-s3", "S3 Starter", "esp32:esp32:esp32s3", 20L,
        )
        assertIs<AppResult.Success<Project>>(ok)
        val manifestRead = assertIs<FileResult.Ok<String>>(store.read(FilePath.of(ProjectManifest.MANIFEST_FILENAME))).value
        assertTrue(manifestRead.contains("S3 Starter"))
        val mainRead = assertIs<FileResult.Ok<String>>(store.read(FilePath.of("src/main.ino"))).value
        assertTrue(mainRead.contains("ESP.getChipRevision"))
        assertIs<FileResult.Ok<String>>(store.read(FilePath.of("include/config.h")))
    }

    @Test
    fun zipExportThenImportRoundTripsProjectAndManifest() {
        val manifest = ProjectManifest(
            projectId = "p-zip",
            name = "Blink Export",
            boardFqbn = "arduino:avr:uno",
            boardOptions = mapOf("cpu" to "atmega328p"),
        )
        val files = mapOf(
            "src/main.ino" to "void setup(){} void loop(){}\n".encodeToByteArray(),
            "include/pins.h" to "#define LED 13\n".encodeToByteArray(),
        )
        val exported = assertIs<AppResult.Success<ByteArray>>(ProjectArchiveCodec.exportZip(manifest, files)).value
        val imported = assertIs<AppResult.Success<ImportedProjectArchive>>(ProjectArchiveCodec.importZip(exported)).value

        assertEquals(manifest.projectId, imported.manifest.projectId)
        assertEquals(manifest.name, imported.manifest.name)
        assertEquals(manifest.boardFqbn, imported.manifest.boardFqbn)
        assertContentEquals(files["src/main.ino"], imported.files["src/main.ino"])
        assertContentEquals(files["include/pins.h"], imported.files["include/pins.h"])
    }

    @Test
    fun zipImportRejectsPathTraversalMalformedArchiveAndLimits() {
        // Path traversal crafted directly into a stored ZIP archive
        val evilZip = ProjectArchiveCodec.encodeStoredZip(
            mapOf(
                "microide.json" to ProjectManifest(projectId = "p1", name = "Evil").encodeJson().encodeToByteArray(),
                "../escape.txt" to "pwned".encodeToByteArray(),
            ),
        )
        val traversalRes = ProjectArchiveCodec.importZip(evilZip)
        assertIs<AppResult.Failure>(traversalRes)
        val storageErr = assertIs<AppError.Storage>(traversalRes.error)
        assertEquals(StorageKind.PATH_OUTSIDE_ROOT, storageErr.kind)

        // Malformed non-ZIP bytes rejected safely
        val garbageRes = ProjectArchiveCodec.importZip("not-a-zip".encodeToByteArray())
        assertIs<AppResult.Failure>(garbageRes)
        assertEquals("validation.malformed_zip", garbageRes.error.code)

        // Missing microide.json rejected
        val noManifestZip = ProjectArchiveCodec.encodeStoredZip(mapOf("src/main.ino" to "x".encodeToByteArray()))
        val missingRes = ProjectArchiveCodec.importZip(noManifestZip)
        assertIs<AppResult.Failure>(missingRes)
        assertEquals("validation.missing_manifest", missingRes.error.code)

        // File count limit enforced
        val limited = ProjectArchiveCodec.exportZip(
            ProjectManifest(projectId = "p2", name = "TooMany"),
            mapOf("a.ino" to ByteArray(1), "b.ino" to ByteArray(1)),
            limits = ZipLimits(maxEntries = 2), // manifest + 2 files = 3 > 2
        )
        assertIs<AppResult.Failure>(limited)
        assertEquals("validation.too_many_entries", limited.error.code)
    }
}
