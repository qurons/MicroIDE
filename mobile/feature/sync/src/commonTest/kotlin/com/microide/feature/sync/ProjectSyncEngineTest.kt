package com.microide.feature.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ProjectSyncEngineTest {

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

    @Test
    fun localProjectMapsToServerIdAndUpdatesInPlaceWithoutDuplicating() = runTest {
        val api = FakeProjectApi(assignServerIds = true)
        val store = InMemoryLocalProjectStore()
        val engine = ProjectSyncEngine(api, store)

        // 1) Local-only project created with client id -> pushed, receives server id "srv-1"
        engine.editLocally(snap("local-1", "v1"))
        assertIs<SyncState.UpToDate>(engine.sync())
        val afterFirstPush = store.get("local-1")!!
        assertEquals("srv-1", afterFirstPush.remoteId)
        assertEquals(setOf("local-1"), store.keys()) // local id preserved, no duplicate pulled
        assertEquals(1, api.remote.size)

        // 2) Re-syncing without changes keeps the mapping intact
        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals(setOf("local-1"), store.keys())
        assertEquals(1, api.remote.size)

        // 3) Local edit updates "srv-1" in place (does NOT create "srv-2")
        engine.editLocally(snap("local-1", "v2"))
        assertIs<SyncState.UpToDate>(engine.sync())
        assertEquals(1, api.remote.size)
        assertEquals("v2", api.remote["srv-1"]?.content)
        assertEquals("srv-1", store.get("local-1")?.remoteId)
        assertEquals(api.remote["srv-1"]?.version, store.get("local-1")?.baseVersion)
    }

    @Test
    fun conflictAndResolutionPreserveClientToServerIdMapping() = runTest {
        val api = FakeProjectApi(assignServerIds = true)
        val store = InMemoryLocalProjectStore()
        val engine = ProjectSyncEngine(api, store)

        engine.editLocally(snap("local-1", "base"))
        engine.sync()
        val serverId = store.get("local-1")!!.remoteId!!
        val baseVersion = store.get("local-1")!!.baseVersion

        // Both sides diverge
        engine.editLocally(snap("local-1", "local-fork"))
        api.seed(ProjectSnapshot(serverId, "P-local-1", "arduino:avr:uno", "remote-fork", baseVersion + 1))

        val state = engine.sync()
        assertIs<SyncState.Conflicts>(state)
        assertEquals("local-1", state.conflicts[0].projectId)
        assertEquals(serverId, state.conflicts[0].remote.id)

        // Resolve KEEP_LOCAL updates the mapped server record in place
        assertIs<SyncState.UpToDate>(engine.resolveConflict("local-1", ConflictResolution.KEEP_LOCAL))
        assertEquals(1, api.remote.size)
        assertEquals("local-fork", api.remote[serverId]?.content)
        assertEquals(serverId, store.get("local-1")?.remoteId)

        // Diverge again and resolve KEEP_REMOTE: local key + remoteId stay intact
        val vAfterKeepLocal = store.get("local-1")!!.baseVersion
        engine.editLocally(snap("local-1", "local-fork-2"))
        api.seed(ProjectSnapshot(serverId, "P-local-1", "arduino:avr:uno", "remote-win", vAfterKeepLocal + 1))
        assertIs<SyncState.Conflicts>(engine.sync())
        assertIs<SyncState.UpToDate>(engine.resolveConflict("local-1", ConflictResolution.KEEP_REMOTE))
        assertEquals("local-1", store.get("local-1")?.snapshot?.id)
        assertEquals("remote-win", store.get("local-1")?.snapshot?.content)
        assertEquals(serverId, store.get("local-1")?.remoteId)
    }
}
