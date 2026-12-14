package com.microide.feature.sync

/** In-memory fake of the MI-140 project server for sync tests (MI-141/MI-021). */
class FakeProjectApi(var offline: Boolean = false) : ProjectApi {

    val remote = mutableMapOf<String, ProjectSnapshot>()
    private var version = 100L

    override suspend fun list(): List<ProjectSnapshot> {
        if (offline) throw SyncUnavailableException("no network")
        return remote.values.toList()
    }

    override suspend fun push(snapshot: ProjectSnapshot): ProjectSnapshot {
        val stored = snapshot.copy(version = ++version)
        remote[stored.id] = stored
        return stored
    }

    fun seed(snapshot: ProjectSnapshot) {
        remote[snapshot.id] = snapshot
        if (snapshot.version > version) version = snapshot.version
    }
}
