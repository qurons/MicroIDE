package com.microide.feature.sync

import com.microide.core.common.time.EpochClock
import com.microide.core.db.Local_project
import com.microide.core.db.MicroIdeDatabase

/**
 * SQLDelight-backed {@link LocalProjectStore} (MI-021) implementing the MI-141 sync port over the
 * `core/db` `local_project` table. Persists the local working copy + sync metadata (dirty/base version), so
 * projects survive app restarts. {@link #replaceAll} runs in a single SQLDelight transaction (atomic save).
 */
class SqlDelightLocalProjectStore(
    private val db: MicroIdeDatabase,
    private val clock: EpochClock = EpochClock.System,
) : LocalProjectStore {

    private val queries get() = db.local_projectQueries

    override fun get(id: String): LocalEntry? = queries.selectById(id).executeAsOneOrNull()?.toEntry()

    override fun keys(): Set<String> = queries.selectKeys().executeAsList().toSet()

    override fun put(id: String, entry: LocalEntry) {
        queries.upsert(
            id,
            entry.remoteId,
            entry.snapshot.name,
            entry.snapshot.boardFqbn,
            entry.snapshot.content,
            if (entry.dirty) 1L else 0L,
            entry.baseVersion,
            clock.nowMillis(),
        )
    }

    override fun remove(id: String) {
        queries.deleteById(id)
    }

    /** Atomic bulk replace (single transaction) — the MI-021 atomic save strategy. */
    fun replaceAll(entries: List<LocalEntry>) {
        db.transaction {
            queries.deleteAll()
            entries.forEach { put(it.snapshot.id, it) }
        }
    }

    fun count(): Long = queries.count().executeAsOne()

    private fun Local_project.toEntry() = LocalEntry(
        ProjectSnapshot(id, name, board_fqbn, content, base_version),
        dirty = dirty != 0L,
        baseVersion = base_version,
        remoteId = remote_id,
    )
}
