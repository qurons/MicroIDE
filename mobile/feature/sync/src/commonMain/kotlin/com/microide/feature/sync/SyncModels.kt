package com.microide.feature.sync

/**
 * A project's synced data + monotonic server version (MI-141 / P2-01).
 * Multi-file workspaces populate [files] (relative path -> UTF-8 content); legacy single-file callers
 * continue using [content].
 */
data class ProjectSnapshot(
    val id: String,
    val name: String,
    val boardFqbn: String,
    val content: String,
    val version: Long,
    val files: Map<String, String> = emptyMap(),
)

/**
 * Local record: the working snapshot, whether it has unsynced local edits ([dirty]), the [baseVersion]
 * last reconciled with the server, and the optional [remoteId] (server-assigned UUID, null until first push).
 * Conflict detection compares [baseVersion] against the remote version; [remoteId] bridges client-generated
 * local IDs and server-assigned UUIDs (MI-141).
 */
data class LocalEntry(
    val snapshot: ProjectSnapshot,
    val dirty: Boolean,
    val baseVersion: Long,
    val remoteId: String? = null,
)

enum class ConflictResolution { KEEP_LOCAL, KEEP_REMOTE }

/** A two-sided change: both local and remote diverged from [baseVersion]. Never auto-overwritten. */
data class SyncConflict(
    val projectId: String,
    val local: ProjectSnapshot,
    val remote: ProjectSnapshot,
    val baseVersion: Long,
)

sealed interface SyncState {
    data object Idle : SyncState
    data object Syncing : SyncState
    data object UpToDate : SyncState
    data class Conflicts(val conflicts: List<SyncConflict>) : SyncState
    data class Offline(val message: String) : SyncState
}
