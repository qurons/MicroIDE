package com.microide.feature.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Two-way project sync engine (MI-141) over a [ProjectApi] (server) and [LocalProjectStore].
 *
 * Per project it compares the local working copy (with its last-synced [LocalEntry.baseVersion]) against the
 * remote version:
 * - only local changed  -> push
 * - only remote changed -> pull
 * - both changed         -> recorded as a [SyncConflict] and NEVER auto-overwritten; the user resolves via
 *   [resolveConflict] (KEEP_LOCAL / KEEP_REMOTE).
 * Server-unreachable errors set [SyncState.Offline] so the caller can [sync] again to retry.
 */
class ProjectSyncEngine(private val api: ProjectApi, private val store: LocalProjectStore) {

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    /** Records a local edit (marks the entry dirty; baseVersion preserved for conflict detection). */
    fun editLocally(snapshot: ProjectSnapshot) {
        val base = store.get(snapshot.id)?.baseVersion ?: 0L
        store.put(snapshot.id, LocalEntry(snapshot, dirty = true, baseVersion = base))
    }

    suspend fun sync(): SyncState {
        _state.value = SyncState.Syncing
        val remote = try {
            api.list()
        } catch (e: SyncUnavailableException) {
            _state.value = SyncState.Offline(e.message ?: "server unreachable")
            return _state.value
        }
        val remoteById = remote.associateBy { it.id }
        val conflicts = mutableListOf<SyncConflict>()

        for (id in (store.keys() + remoteById.keys)) {
            val local = store.get(id)
            val rem = remoteById[id]
            when {
                local == null && rem != null -> store.put(id, LocalEntry(rem, dirty = false, baseVersion = rem.version))
                local != null && rem == null -> {
                    if (local.dirty) {
                        val pushed = api.push(local.snapshot)
                        store.put(id, LocalEntry(pushed, dirty = false, baseVersion = pushed.version))
                    } else {
                        store.remove(id) // deleted on server, no local changes
                    }
                }
                local != null && rem != null -> {
                    val localChanged = local.dirty
                    val remoteChanged = rem.version != local.baseVersion
                    when {
                        localChanged && remoteChanged -> conflicts.add(SyncConflict(id, local.snapshot, rem, local.baseVersion))
                        localChanged -> {
                            val pushed = api.push(local.snapshot)
                            store.put(id, LocalEntry(pushed, dirty = false, baseVersion = pushed.version))
                        }
                        remoteChanged -> store.put(id, LocalEntry(rem, dirty = false, baseVersion = rem.version))
                        else -> Unit // in sync
                    }
                }
            }
        }
        _state.value = if (conflicts.isEmpty()) SyncState.UpToDate else SyncState.Conflicts(conflicts.toList())
        return _state.value
    }

    /** Applies the user's choice for one conflict; returns the resulting state. */
    suspend fun resolveConflict(projectId: String, resolution: ConflictResolution): SyncState {
        val conflict = (_state.value as? SyncState.Conflicts)?.conflicts?.firstOrNull { it.projectId == projectId }
            ?: return _state.value
        when (resolution) {
            ConflictResolution.KEEP_LOCAL -> {
                val pushed = api.push(conflict.local)
                store.put(projectId, LocalEntry(pushed, dirty = false, baseVersion = pushed.version))
            }
            ConflictResolution.KEEP_REMOTE ->
                store.put(projectId, LocalEntry(conflict.remote, dirty = false, baseVersion = conflict.remote.version))
        }
        val remaining = (_state.value as SyncState.Conflicts).conflicts.filterNot { it.projectId == projectId }
        _state.value = if (remaining.isEmpty()) SyncState.UpToDate else SyncState.Conflicts(remaining)
        return _state.value
    }
}
