package com.microide.feature.catalog

import kotlin.math.ceil

/**
 * In-memory board catalog for the PoC app shell (MI-042), seeded with the same two boards as the backend
 * catalog (MI-040/MI-041). Mirrors the [com.microide.feature.build.api.InMemoryBuildApi] pattern: the flow
 * runs without a server; production swaps in a Ktor client against `/api/v1/boards`.
 */
class DemoBoardApi(
    private val boards: List<Board> = defaultBoards(),
) : BoardApi {

    override suspend fun list(query: String, page: Int, size: Int): BoardPage {
        val needle = query.lowercase()
        val filtered = if (query.isBlank()) boards
        else boards.filter { it.fqbn.lowercase().contains(needle) || it.name.lowercase().contains(needle) }
        val from = (page * size).coerceAtMost(filtered.size)
        val to = (from + size).coerceAtMost(filtered.size)
        return BoardPage(
            items = filtered.subList(from, to),
            page = page,
            size = size,
            totalElements = filtered.size.toLong(),
            totalPages = if (size <= 0) 0 else ceil(filtered.size / size.toDouble()).toInt(),
        )
    }

    override suspend fun detail(fqbn: String): Board =
        boards.firstOrNull { it.fqbn == fqbn } ?: throw CatalogUnavailableException("no such board: $fqbn")

    override suspend fun packages(fqbn: String): List<PackageVersion> {
        val board = boards.firstOrNull { it.fqbn == fqbn } ?: return emptyList()
        return listOf(PackageVersion(board.packageId, board.packageId, board.packageVersion))
    }

    companion object {
        fun defaultBoards(): List<Board> = listOf(
            Board(
                fqbn = "arduino:avr:uno",
                name = "Arduino Uno",
                packageId = "arduino:avr",
                packageVersion = "1.8.8",
                uploadProtocol = "ARDUINO_STK500",
            ),
            Board(
                fqbn = "esp32:esp32:esp32s3",
                name = "ESP32-S3 Dev Module",
                packageId = "esp32:esp32",
                packageVersion = "4.0.0",
                uploadProtocol = "ESPTOOL",
                options = listOf(
                    BoardOption("FlashMode", "Flash Mode", listOf("dio", "dout", "qio", "qout"), "dio"),
                    BoardOption("FlashSize", "Flash Size", listOf("2MB", "4MB", "8MB", "16MB"), "8MB", required = true),
                    BoardOption("PSRAM", "PSRAM", listOf("disabled", "enabled"), null, required = true),
                ),
            ),
        )
    }
}
