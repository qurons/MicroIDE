package com.microide.feature.project

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Project domain model & validation rules (MI-020, SPEC-PROJ-001 v1.0 APPROVED).
 * Completely platform-independent; enforces PROJ-FR-001/002/010/011 and PROJ-BR-001..005.
 */
object ProjectNameValidator {
    const val MIN_LENGTH = 1
    const val MAX_LENGTH = 80

    private val RESERVED_NAMES = setOf(
        ".", "..", "con", "prn", "aux", "nul",
        "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
        "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9",
    )

    /** Validates and trims a project name per PROJ-BR-001 and PROJ-BR-002. */
    fun validate(rawName: String): AppResult<String> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            return AppResult.failure(AppError.Validation("name", "proj_br_001_empty", "Project name cannot be empty"))
        }
        if (trimmed.length > MAX_LENGTH) {
            return AppResult.failure(
                AppError.Validation("name", "proj_br_001_length", "Project name exceeds $MAX_LENGTH characters"),
            )
        }
        if (trimmed.any { it == '/' || it == '\\' || it == ':' || it.code < 0x20 || it.code == 0x7F }) {
            return AppResult.failure(
                AppError.Validation("name", "proj_br_002_illegal_chars", "Project name contains forbidden characters"),
            )
        }
        val base = trimmed.substringBefore('.').lowercase()
        if (trimmed.lowercase() in RESERVED_NAMES || base in RESERVED_NAMES) {
            return AppResult.failure(
                AppError.Validation("name", "proj_br_002_reserved", "Project name is a reserved filesystem name"),
            )
        }
        return AppResult.success(trimmed)
    }
}

@Serializable
data class BuildProfile(
    val name: String,
    val boardFqbn: String,
    val boardOptions: Map<String, String> = emptyMap(),
    val buildFlags: List<String> = emptyList(),
)

/** Versioned project manifest (`microide.json`, PROJ-FR-002, PROJ-FR-011). */
@Serializable
data class ProjectManifest(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val projectId: String,
    val name: String,
    val framework: String = "arduino",
    val boardFqbn: String? = null,
    val boardOptions: Map<String, String> = emptyMap(),
    val buildProfiles: List<BuildProfile> = emptyList(),
) {
    fun encodeJson(): String = JSON.encodeToString(serializer(), this)

    fun validate(): AppResult<ProjectManifest> {
        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            return AppResult.failure(
                AppError.Validation(
                    "schemaVersion",
                    "proj_fr_011_unsupported_schema",
                    "Unsupported manifest schemaVersion=$schemaVersion (expected $CURRENT_SCHEMA_VERSION)",
                ),
            )
        }
        if (projectId.isBlank()) {
            return AppResult.failure(AppError.Validation("projectId", "proj_br_004_blank_id"))
        }
        val validName = ProjectNameValidator.validate(name)
        if (validName is AppResult.Failure) return validName
        return AppResult.success(copy(name = (validName as AppResult.Success).value))
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MANIFEST_FILENAME = "microide.json"
        private val JSON = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            encodeDefaults = true
        }

        fun decodeAndValidate(rawJson: String): AppResult<ProjectManifest> {
            val decoded = runCatching { JSON.decodeFromString(serializer(), rawJson) }.getOrElse {
                return AppResult.failure(AppError.Validation("manifest", "proj_fr_011_malformed_manifest", it.message))
            }
            return decoded.validate()
        }
    }
}

enum class ProjectSyncStatus { LOCAL_ONLY, SYNCED, DIRTY, CONFLICT }

data class ProjectFileRecord(
    val projectId: String,
    val relativePath: String,
    val sizeBytes: Long,
    val modifiedAtMillis: Long,
    val encoding: String = "UTF-8",
)

data class Project(
    val id: String,
    val name: String,
    val description: String? = null,
    val manifest: ProjectManifest,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val lastOpenedAtMillis: Long,
    val syncStatus: ProjectSyncStatus = ProjectSyncStatus.LOCAL_ONLY,
)

/** Platform-independent project repository contract (MI-020 / MI-021). */
interface ProjectRepository {
    fun create(
        id: String,
        name: String,
        boardFqbn: String? = null,
        description: String? = null,
        nowMillis: Long,
    ): AppResult<Project>

    fun open(id: String, nowMillis: Long): AppResult<Project>
    fun get(id: String): Project?
    fun listRecent(): List<Project>
    fun updateManifest(id: String, manifest: ProjectManifest, nowMillis: Long): AppResult<Project>
    fun delete(id: String): AppResult<Unit>
}

/** In-memory reference [ProjectRepository] for unit tests & PoC app shell (PROJ-FR-001..003, PROJ-FR-010/011). */
class InMemoryProjectRepository : ProjectRepository {
    private val projects = linkedMapOf<String, Project>()

    override fun create(
        id: String,
        name: String,
        boardFqbn: String?,
        description: String?,
        nowMillis: Long,
    ): AppResult<Project> {
        if (id.isBlank()) {
            return AppResult.failure(AppError.Validation("id", "proj_br_004_blank_id"))
        }
        if (id in projects) {
            return AppResult.failure(AppError.Conflict("project", "Project id already exists: $id"))
        }
        val validName = when (val res = ProjectNameValidator.validate(name)) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return res
        }
        val manifest = ProjectManifest(
            schemaVersion = ProjectManifest.CURRENT_SCHEMA_VERSION,
            projectId = id,
            name = validName,
            boardFqbn = boardFqbn,
            buildProfiles = boardFqbn?.let { listOf(BuildProfile("default", it)) } ?: emptyList(),
        )
        val project = Project(
            id = id,
            name = validName,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            manifest = manifest,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis,
            lastOpenedAtMillis = nowMillis,
        )
        projects[id] = project
        return AppResult.success(project)
    }

    override fun open(id: String, nowMillis: Long): AppResult<Project> {
        val existing = projects[id] ?: return AppResult.failure(AppError.NotFound("project", id))
        val validManifest = existing.manifest.validate()
        if (validManifest is AppResult.Failure) return validManifest
        val opened = existing.copy(lastOpenedAtMillis = nowMillis)
        projects[id] = opened
        return AppResult.success(opened)
    }

    override fun get(id: String): Project? = projects[id]

    override fun listRecent(): List<Project> =
        projects.values.sortedByDescending { it.lastOpenedAtMillis }

    override fun updateManifest(id: String, manifest: ProjectManifest, nowMillis: Long): AppResult<Project> {
        val existing = projects[id] ?: return AppResult.failure(AppError.NotFound("project", id))
        if (manifest.projectId != id) {
            return AppResult.failure(AppError.Validation("projectId", "proj_br_004_immutable_id"))
        }
        val validated = when (val res = manifest.validate()) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return res
        }
        val updated = existing.copy(name = validated.name, manifest = validated, updatedAtMillis = nowMillis)
        projects[id] = updated
        return AppResult.success(updated)
    }

    override fun delete(id: String): AppResult<Unit> {
        if (projects.remove(id) == null) {
            return AppResult.failure(AppError.NotFound("project", id))
        }
        return AppResult.success(Unit)
    }
}
