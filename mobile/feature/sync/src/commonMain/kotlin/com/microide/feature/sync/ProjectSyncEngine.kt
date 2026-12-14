package com.microide.feature.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Two-way project sync engine (MI-141) over a [ProjectApi] (server) and [LocalProjectStore].
 *
 * Per project it bridges client-generated local IDs with server-assigned UUIDs via [LocalEntry.remoteId] and
 * compares the local working copy (with its last-synced [LocalEntry.baseVersion]) against the remote
 * monotonic version:
 * - only local changed  -> push (create when unmapped, update in place via `remoteId` when mapped)
 * - only remote changed -> pull (preserving the local id + `remoteId` mapping)
 * - both changed        -> recorded as a [SyncConflict] and NEVER auto-overwritten; the user resolves via
 *   [resolveConflict] (KEEP_LOCAL / KEEP_REMOTE).
 * Server-unreachable errors set [SyncState.Offline] so the caller can [sync] again to retry.
 */
class ProjectSyncEngine(private val api: ProjectApi, private val store: LocalProjectStore) {

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    /** Records a local edit (marks the entry dirty; baseVersion and remoteId preserved for reconciliation). */
    fun editLocally(snapshot: ProjectSnapshot) {
        val existing = store.get(snapshot.id)
        val base = existing?.baseVersion ?: 0L
        store.put(snapshot.id, LocalEntry(snapshot, dirty = true, baseVersion = base, remoteId = existing?.remoteId))
    }

    suspend fun sync(): SyncState {
        _state.value = SyncState.Syncing
        return try {
            val remote = api.list()
            val remoteById = remote.associateBy { it.id }
            val matchedRemoteIds = mutableSetOf<String>()
            val conflicts = mutableListOf<SyncConflict>()

            for (localId in store.keys()) {
                val local = store.get(localId) ?: continue
                val serverKey = local.remoteId ?: localId
                val rem = remoteById[serverKey]
                if (rem != null) {
                    matchedRemoteIds += rem.id
                    val localChanged = local.dirty
                    val remoteChanged = rem.version != local.baseVersion
                    when {
                        localChanged && remoteChanged ->
                            conflicts.add(SyncConflict(localId, local.snapshot, rem, local.baseVersion))
                        localChanged -> {
                            val pushed = api.push(local.snapshot, remoteId = rem.id)
                            store.put(
                                localId,
                                LocalEntry(
                                    snapshot = local.snapshot.copy(version = pushed.version),
                                    dirty = false,
                                    baseVersion = pushed.version,
                                    remoteId = pushed.id,
                                ),
                            )
                        }
                        remoteChanged -> store.put(
                            localId,
                            LocalEntry(
                                snapshot = rem.copy(id = localId),
                                dirty = false,
                                baseVersion = rem.version,
                                remoteId = rem.id,
                            ),
                        )
                        else -> if (local.remoteId == null) {
                            store.put(localId, local.copy(remoteId = rem.id))
                        }
                    }
                } else if (local.dirty) {
                    // New local project or locally edited copy whose server record was removed -> create on server
                    val pushed = api.push(local.snapshot, remoteId = null)
                    matchedRemoteIds += pushed.id
                    store.put(
                        localId,
                        LocalEntry(
                            snapshot = local.snapshot.copy(version = pushed.version),
                            dirty = false,
                            baseVersion = pushed.version,
                            remoteId = pushed.id,
                        ),
                    )
                } else {
                    store.remove(localId) // deleted on server, no local changes
                }
            }

            // Pull remote projects not yet tracked locally.
            for (rem in remote) {
                if (rem.id !in matchedRemoteIds) {
                    store.put(
                        rem.id,
                        LocalEntry(rem, dirty = false, baseVersion = rem.version, remoteId = rem.id),
                    )
                }
            }

            _state.value = if (conflicts.isEmpty()) SyncState.UpToDate else SyncState.Conflicts(conflicts.toList())
            _state.value
        } catch (e: SyncUnavailableException) {
            _state.value = SyncState.Offline(e.message ?: "server unreachable")
            _state.value
        }
    }

    /** Applies the user's choice for one conflict; returns the resulting state. */
    suspend fun resolveConflict(projectId: String, resolution: ConflictResolution): SyncState {
        val current = _state.value as? SyncState.Conflicts ?: return _state.value
        val conflict = current.conflicts.firstOrNull { it.projectId == projectId } ?: return _state.value
        try {
            when (resolution) {
                ConflictResolution.KEEP_LOCAL -> {
                    val pushed = api.push(conflict.local, remoteId = conflict.remote.id)
                    store.put(
                        projectId,
                        LocalEntry(
                            snapshot = conflict.local.copy(version = pushed.version),
                            dirty = false,
                            baseVersion = pushed.version,
                            remoteId = pushed.id,
                        ),
                    )
                }
                ConflictResolution.KEEP_REMOTE -> store.put(
                    projectId,
                    LocalEntry(
                        snapshot = conflict.remote.copy(id = projectId),
                        dirty = false,
                        baseVersion = conflict.remote.version,
                        remoteId = conflict.remote.id,
                    ),
                )
            }
        } catch (e: SyncUnavailableException) {
            _state.value = SyncState.Offline(e.message ?: "server unreachable")
            return _state.value
        }
        val remaining = current.conflicts.filterNot { it.projectId == projectId }
        _state.value = if (remaining.isEmpty()) SyncState.UpToDate else SyncState.Conflicts(remaining)
        return _state.value
    }
}
