package com.microide.feature.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ProjectSyncEngineTest {

    private class FakeProjectApi(var offline: Boolean = false) : ProjectApi {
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

    private fun snap(id: String, content: String, version: Long = 0) =
        ProjectSnapshot(id, "P-$id", "arduino:avr:uno", content, version)

    @Test
    fun firstSyncPullsNewRemoteProject() = runTest {
        val api = FakeProjectApi()
        api.seed(snap("a", "remote-v1", version = 5))
        val store = InMemoryLocalProjectStore()
        val engine = ProjectSyncEngine(api, store)

        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals("remote-v1", store.get("a")?.snapshot?.content)
        assertEquals(5L, store.get("a")?.baseVersion)
    }

    @Test
    fun localOnlyEditIsPushed() = runTest {
        val api = FakeProjectApi()
        api.seed(snap("a", "shared", version = 5))
        val store = InMemoryLocalProjectStore()
        store.put("a", LocalEntry(snap("a", "shared", version = 5), dirty = false, baseVersion = 5))
        val engine = ProjectSyncEngine(api, store)

        engine.editLocally(snap("a", "local-edited", version = 5))
        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals("local-edited", api.remote["a"]?.content) // pushed to server
        assertFalseLocalDirty(store)
    }

    private fun assertFalseLocalDirty(store: LocalProjectStore) {
        assertTrue(store.get("a")?.dirty == false)
    }

    @Test
    fun remoteOnlyChangeIsPulled() = runTest {
        val api = FakeProjectApi()
        api.seed(snap("a", "shared", version = 5))
        val store = InMemoryLocalProjectStore()
        store.put("a", LocalEntry(snap("a", "shared", version = 5), dirty = false, baseVersion = 5))
        val engine = ProjectSyncEngine(api, store)

        api.seed(snap("a", "server-updated", version = 6)) // server advanced
        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals("server-updated", store.get("a")?.snapshot?.content)
    }

    @Test
    fun twoSidedChangeIsConflictAndNotOverwritten() = runTest {
        val api = FakeProjectApi()
        api.seed(snap("a", "shared", version = 5))
        val store = InMemoryLocalProjectStore()
        store.put("a", LocalEntry(snap("a", "shared", version = 5), dirty = false, baseVersion = 5))
        val engine = ProjectSyncEngine(api, store)

        engine.editLocally(snap("a", "local-edit", version = 5))
        api.seed(snap("a", "server-edit", version = 6))

        val state = engine.sync()
        assertIs<SyncState.Conflicts>(state)
        assertEquals(1, state.conflicts.size)
        assertEquals("local-edit", state.conflicts[0].local.content)
        assertEquals("server-edit", state.conflicts[0].remote.content)
        // no auto-overwrite: server still has server-edit, local still dirty
        assertEquals("server-edit", api.remote["a"]?.content)
        assertTrue(store.get("a")!!.dirty)
    }

    @Test
    fun resolveKeepLocalPushesLocal() = runTest {
        val api = FakeProjectApi()
        api.seed(snap("a", "shared", version = 5))
        val store = InMemoryLocalProjectStore()
        store.put("a", LocalEntry(snap("a", "shared", version = 5), dirty = false, baseVersion = 5))
        val engine = ProjectSyncEngine(api, store)
        engine.editLocally(snap("a", "local-edit", version = 5))
        api.seed(snap("a", "server-edit", version = 6))
        engine.sync()

        assertIs<SyncState.UpToDate>(engine.resolveConflict("a", ConflictResolution.KEEP_LOCAL))
        assertEquals("local-edit", api.remote["a"]?.content)
    }

    @Test
    fun resolveKeepRemoteAdoptsServerVersion() = runTest {
        val api = FakeProjectApi()
        api.seed(snap("a", "shared", version = 5))
        val store = InMemoryLocalProjectStore()
        store.put("a", LocalEntry(snap("a", "shared", version = 5), dirty = false, baseVersion = 5))
        val engine = ProjectSyncEngine(api, store)
        engine.editLocally(snap("a", "local-edit", version = 5))
        api.seed(snap("a", "server-edit", version = 6))
        engine.sync()

        assertIs<SyncState.UpToDate>(engine.resolveConflict("a", ConflictResolution.KEEP_REMOTE))
        assertEquals("server-edit", store.get("a")?.snapshot?.content)
        assertTrue(store.get("a")!!.dirty == false)
    }

    @Test
    fun offlineThenRetrySucceeds() = runTest {
        val api = FakeProjectApi(offline = true)
        val store = InMemoryLocalProjectStore()
        val engine = ProjectSyncEngine(api, store)

        assertIs<SyncState.Offline>(engine.sync())

        api.offline = false
        api.seed(snap("a", "remote", version = 1))
        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals("remote", store.get("a")?.snapshot?.content)
    }
}
