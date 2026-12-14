package com.microide.feature.catalog.library

import com.microide.feature.catalog.CatalogSource

/** Normalized library entry returned by the MI-130 catalog API (MI-132). */
data class LibraryItem(
    val id: String,
    val name: String,
    val author: String,
    val summary: String,
    val license: String,
    val sourceName: String,
    val untrusted: Boolean,
    val latestVersion: String,
)

/** One direct library requirement added by the user to a project. */
data class LibraryDependencyRequest(
    val libraryId: String,
    val constraint: String,
)

/** One pinned dependency entry inside a resolved MI-131 lockfile (forwarded to cloud builds). */
data class LockedDependency(
    val libraryId: String,
    val version: String,
    val sha256: String,
    val sourceName: String = "",
    val untrusted: Boolean = false,
)

/** Resolved dependency lockfile produced by MI-131 `/api/v1/libraries/resolve`. */
data class DependencyLockfile(
    val schemaVersion: Int,
    val contentSha256: String,
    val packages: List<LockedDependency>,
)

/** Result of loading libraries via [LibraryRepository], noting live vs cached offline source. */
data class LibraryCatalogOutcome(
    val libraries: List<LibraryItem>,
    val source: CatalogSource,
)
