package com.microide.feature.sync

/** Thrown by [ProjectApi] when the server is unreachable — drives the Offline sync state (MI-141). */
class SyncUnavailableException(message: String) : RuntimeException(message)

/**
 * Server contract for project sync (MI-141), mirroring the MI-140 backend CRUD. The engine depends only on
 * this, so the transport (real Ktor HTTP client) is swappable; tests use a fake. When [remoteId] is null,
 * [push] creates a new server project and returns the server-assigned id and monotonic version; when
 * [remoteId] is non-null, [push] updates that server project in place.
 */
interface ProjectApi {
    suspend fun list(): List<ProjectSnapshot>
    suspend fun push(snapshot: ProjectSnapshot, remoteId: String? = null): ProjectSnapshot
}

/** Local persistence port (SQLDelight-backed in production, MI-014/MI-021). */
interface LocalProjectStore {
    fun get(id: String): LocalEntry?
    fun keys(): Set<String>
    fun put(id: String, entry: LocalEntry)
    fun remove(id: String)
}

class InMemoryLocalProjectStore : LocalProjectStore {
    private val map = mutableMapOf<String, LocalEntry>()
    override fun get(id: String): LocalEntry? = map[id]
    override fun keys(): Set<String> = map.keys.toSet()
    override fun put(id: String, entry: LocalEntry) { map[id] = entry }
    override fun remove(id: String) { map.remove(id) }
}
