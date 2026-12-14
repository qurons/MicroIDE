package com.microide.feature.catalog

import com.microide.core.db.Board as BoardRow
import com.microide.core.db.MicroIdeDatabase
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * SQLDelight-backed [BoardCache] (MI-042 follow-up) over the `core/db` `board` table. Persists the last
 * catalog snapshot so the board browser keeps working offline across app restarts. [saveAll] runs in a single
 * transaction (atomic replace), mirroring the MI-021 local-store strategy. Options are stored as a JSON array.
 */
class SqlDelightBoardCache(private val db: MicroIdeDatabase) : BoardCache {

    private val queries get() = db.boardQueries
    private val json = Json { ignoreUnknownKeys = true }
    private val optionsCodec = ListSerializer(BoardOptionDto.serializer())

    override fun saveAll(boards: List<Board>) {
        db.transaction {
            queries.deleteAll()
            boards.forEach { board ->
                val options = board.options.map {
                    BoardOptionDto(it.id, it.label, it.values.map { v -> OptionValueDto(v, v) }, it.defaultValue, it.required)
                }
                queries.upsert(
                    board.fqbn,
                    board.name,
                    board.packageId,
                    board.packageVersion,
                    board.uploadProtocol,
                    json.encodeToString(optionsCodec, options),
                )
            }
        }
    }

    override fun loadAll(): List<Board> = queries.selectAll().executeAsList().map { it.toDomain() }

    fun byFqbn(fqbn: String): Board? = queries.byFqbn(fqbn).executeAsOneOrNull()?.toDomain()

    fun count(): Long = queries.count().executeAsOne()

    private fun BoardRow.toDomain(): Board = Board(
        fqbn = fqbn,
        name = name,
        packageId = package_id,
        packageVersion = package_version,
        uploadProtocol = upload_protocol,
        options = json.decodeFromString(optionsCodec, options_json)
            .map { BoardOption(it.id, it.label, it.values.map(OptionValueDto::value), it.defaultValue, it.required) },
    )
}
