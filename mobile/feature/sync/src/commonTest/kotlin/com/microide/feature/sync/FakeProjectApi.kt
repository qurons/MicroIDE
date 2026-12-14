package com.microide.feature.sync

/**
 * In-memory fake of the MI-140 project server for sync tests (MI-141/MI-021).
 * When [assignServerIds] is true, creating a project (`remoteId == null`) allocates a distinct server id
 * (`srv-1`, `srv-2`, …) mirroring the backend's UUID assignment; updates (`remoteId != null`) mutate in place.
 */
class FakeProjectApi(
    var offline: Boolean = false,
    private val assignServerIds: Boolean = false,
) : ProjectApi {

    val remote = mutableMapOf<String, ProjectSnapshot>()
    private var version = 100L
    private var nextServerSeq = 0

    override suspend fun list(): List<ProjectSnapshot> {
        if (offline) throw SyncUnavailableException("no network")
        return remote.values.toList()
    }

    override suspend fun push(snapshot: ProjectSnapshot, remoteId: String?): ProjectSnapshot {
        if (offline) throw SyncUnavailableException("no network")
        val targetId = remoteId ?: if (assignServerIds) "srv-${++nextServerSeq}" else snapshot.id
        val stored = snapshot.copy(id = targetId, version = ++version)
        remote[targetId] = stored
        return stored
    }

    fun seed(snapshot: ProjectSnapshot) {
        remote[snapshot.id] = snapshot
        if (snapshot.version > version) version = snapshot.version
    }
}
