package com.microide.core.db

/**
 * Thin repository over the SQLDelight-generated [MicroIdeDatabase] (MI-014 PoC). Demonstrates the CRUD and
 * migration behaviour the persistence decision must support; the domain model split (MI-020) and the
 * platform driver wiring (expect/actual) land with MI-021.
 *
 * The generated `Project` row type is returned directly here for the PoC; MI-020 will map it to a
 * platform-independent domain object.
 */
class ProjectRepository(private val db: MicroIdeDatabase) {

    private val queries get() = db.projectQueries

    fun list(): List<Project> = queries.all().executeAsList()

    fun get(id: Long): Project? = queries.byId(id).executeAsOneOrNull()

    fun create(name: String, boardFqbn: String?, createdAt: Long): Long {
        queries.insert(name, boardFqbn, createdAt)
        return queries.lastInsertId().executeAsOne()
    }

    fun rename(id: Long, name: String) {
        queries.updateName(name, id)
    }

    fun delete(id: Long) {
        queries.deleteById(id)
    }

    fun count(): Long = queries.count().executeAsOne()
}
