package com.microide.feature.catalog

/**
 * Board catalog domain model (MI-042), mirroring the MI-040/MI-041 backend `BoardDefinition` shape.
 * Kept platform-independent so the browser renders from either the network or the cached snapshot.
 */
data class Board(
    val fqbn: String,
    val name: String,
    val packageId: String,
    val packageVersion: String,
    val uploadProtocol: String,
    val options: List<BoardOption> = emptyList(),
)

/**
 * A configurable board option (e.g. flash mode) with its selectable values (MI-042 / MI-042 option editor).
 * Mirrors the backend `BoardOption`: [required] options must be given an explicit value, and [defaultValue]
 * (nullable — some required options have none) seeds the initial selection.
 */
data class BoardOption(
    val id: String,
    val label: String,
    val values: List<String>,
    val defaultValue: String? = null,
    val required: Boolean = false,
)

/** One published version of a platform package (core). */
data class PackageVersion(
    val id: String,
    val name: String,
    val version: String,
    val maintainer: String = "",
)

/** A page of boards returned by [BoardApi.list] (mirrors backend PagedResponse). */
data class BoardPage(
    val items: List<Board>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)
