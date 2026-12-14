package com.microide.feature.catalog.library

/** Thrown when the backend library service is unreachable — triggers offline cache fallback (MI-132). */
class LibraryApiUnavailableException(message: String) : RuntimeException(message)

/** Thrown when dependency resolution detects incompatible constraints (HTTP 409 from MI-131). */
class LibraryResolveConflictException(message: String) : RuntimeException(message)

/** Client contract for the MI-130 / MI-131 backend Library API (`/api/v1/libraries`). */
interface LibraryApi {
    suspend fun search(query: String = ""): List<LibraryItem>
    suspend fun resolve(dependencies: List<LibraryDependencyRequest>): DependencyLockfile
}

/**
 * Offline demo implementation mirroring the backend seed catalog (MI-130/MI-131) so the Library Manager
 * runs cleanly without a server and in unit tests.
 */
class DemoLibraryApi(
    private val libraries: List<LibraryItem> = defaultLibraries(),
) : LibraryApi {

    override suspend fun search(query: String): List<LibraryItem> {
        if (query.isBlank()) return libraries
        val needle = query.trim().lowercase()
        return libraries.filter {
            it.id.contains(needle) ||
                it.name.lowercase().contains(needle) ||
                it.summary.lowercase().contains(needle)
        }
    }

    override suspend fun resolve(dependencies: List<LibraryDependencyRequest>): DependencyLockfile {
        // Detect direct conflicting constraints on the same library id in offline demo mode.
        val grouped = dependencies.groupBy { it.libraryId.lowercase() }
        for ((id, reqs) in grouped) {
            val distinct = reqs.map { it.constraint.trim() }.distinct()
            if (distinct.size > 1) {
                throw LibraryResolveConflictException("Conflicting constraints for '$id': ${distinct.joinToString(", ")}")
            }
        }
        val byId = libraries.associateBy { it.id }
        val resolved = linkedMapOf<String, LockedDependency>()
        fun addWithTransitives(id: String) {
            if (id in resolved) return
            val lib = byId[id] ?: throw LibraryResolveConflictException("Library '$id' not found")
            resolved[id] = LockedDependency(
                libraryId = lib.id,
                version = lib.latestVersion,
                sha256 = "demo-sha-${lib.id}-${lib.latestVersion}",
                sourceName = lib.sourceName,
                untrusted = lib.untrusted,
            )
            TRANSITIVE_DEPS[id].orEmpty().forEach(::addWithTransitives)
        }
        dependencies.map { it.libraryId.lowercase() }.sorted().forEach(::addWithTransitives)
        val ordered = resolved.values.sortedBy { it.libraryId }
        val digest = "demo-lock-" + ordered.joinToString("|") { "${it.libraryId}@${it.version}" }.hashCode().toUInt().toString(16)
        return DependencyLockfile(schemaVersion = 1, contentSha256 = digest, packages = ordered)
    }

    companion object {
        private val TRANSITIVE_DEPS = mapOf(
            "adafruit-bme280" to listOf("adafruit-busio", "adafruit-sensor"),
            "dht-sensor" to listOf("adafruit-sensor"),
        )

        fun defaultLibraries(): List<LibraryItem> = listOf(
            LibraryItem("adafruit-bme280", "Adafruit BME280 Library", "Adafruit", "Temperature, humidity and pressure sensor driver", "BSD-3-Clause", "Arduino Library Registry", false, "2.2.4"),
            LibraryItem("adafruit-busio", "Adafruit BusIO", "Adafruit", "I2C, SPI and register helper abstractions", "MIT", "Arduino Library Registry", false, "1.16.1"),
            LibraryItem("adafruit-sensor", "Adafruit Unified Sensor", "Adafruit", "Common sensor interface layer", "Apache-2.0", "Arduino Library Registry", false, "1.1.14"),
            LibraryItem("arduinojson", "ArduinoJson", "Benoit Blanchon", "C++ JSON serialization library for embedded devices", "MIT", "Arduino Library Registry", false, "7.2.0"),
            LibraryItem("dht-sensor", "DHT sensor library", "Adafruit", "Driver for DHT11/DHT22 humidity and temperature sensors", "MIT", "Arduino Library Registry", false, "1.4.6"),
            LibraryItem("pubsubclient", "PubSubClient", "Nick O'Leary", "MQTT messaging client for Arduino and ESP32", "MIT", "Arduino Library Registry", false, "2.8.0"),
        )
    }
}
