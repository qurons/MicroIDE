package com.microide.feature.project

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Persistent [ProjectRepository] (MI-020 / MI-021, SPEC-PROJ-001 PROJ-FR-004):
 * stores project metadata + manifests as JSON through platform-backed [readJson]/[writeJson] callbacks
 * (e.g. Android `SharedPreferences` / iOS `NSUserDefaults`) so created sketches survive app restarts.
 */
class PersistentProjectRepository(
    private val readJson: () -> String?,
    private val writeJson: (String) -> Unit,
) : ProjectRepository {

    private val projects = linkedMapOf<String, Project>()

    init {
        loadFromStorage()
    }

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
        persist()
        return AppResult.success(project)
    }

    override fun open(id: String, nowMillis: Long): AppResult<Project> {
        val existing = projects[id] ?: return AppResult.failure(AppError.NotFound("project", id))
        val validManifest = existing.manifest.validate()
        if (validManifest is AppResult.Failure) return validManifest
        val opened = existing.copy(lastOpenedAtMillis = nowMillis)
        projects[id] = opened
        persist()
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
        persist()
        return AppResult.success(updated)
    }

    override fun delete(id: String): AppResult<Unit> {
        if (projects.remove(id) == null) {
            return AppResult.failure(AppError.NotFound("project", id))
        }
        persist()
        return AppResult.success(Unit)
    }

    private fun loadFromStorage() {
        val raw = readJson()?.takeIf { it.isNotBlank() } ?: return
        val decoded = runCatching { JSON.decodeFromString(LIST_SERIALIZER, raw) }.getOrNull() ?: return
        projects.clear()
        decoded.forEach { entry ->
            projects[entry.id] = entry.toDomain()
        }
    }

    private fun persist() {
        val encoded = JSON.encodeToString(LIST_SERIALIZER, projects.values.map { it.toStored() })
        writeJson(encoded)
    }

    companion object {
        private val JSON = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        private val LIST_SERIALIZER = ListSerializer(StoredProject.serializer())
    }
}

@Serializable
private data class StoredProject(
    val id: String,
    val name: String,
    val description: String? = null,
    val manifest: ProjectManifest,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val lastOpenedAtMillis: Long,
    val syncStatus: String = ProjectSyncStatus.LOCAL_ONLY.name,
) {
    fun toDomain(): Project = Project(
        id = id,
        name = name,
        description = description,
        manifest = manifest,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        lastOpenedAtMillis = lastOpenedAtMillis,
        syncStatus = ProjectSyncStatus.entries.firstOrNull { it.name == syncStatus } ?: ProjectSyncStatus.LOCAL_ONLY,
    )
}

private fun Project.toStored(): StoredProject = StoredProject(
    id = id,
    name = name,
    description = description,
    manifest = manifest,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    lastOpenedAtMillis = lastOpenedAtMillis,
    syncStatus = syncStatus.name,
)
