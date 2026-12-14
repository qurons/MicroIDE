package com.microide.feature.catalog

import kotlinx.serialization.Serializable

/** Wire DTOs mirroring the MI-041 backend JSON (`BoardDefinition`, `PlatformPackage`, `PagedResponse`). */
@Serializable
data class BoardDto(
    val fqbn: String,
    val name: String,
    val packageId: String,
    val packageVersion: String,
    val uploadProtocol: String = "",
    val options: List<BoardOptionDto> = emptyList(),
)

@Serializable
data class BoardOptionDto(
    val id: String,
    val label: String,
    val values: List<OptionValueDto> = emptyList(),
    val defaultValue: String? = null,
    val required: Boolean = false,
)

@Serializable
data class OptionValueDto(val label: String = "", val value: String)

@Serializable
data class PagedBoardsDto(
    val items: List<BoardDto> = emptyList(),
    val page: Int = 0,
    val size: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
)

@Serializable
data class PackageDto(
    val id: String,
    val name: String = "",
    val maintainer: String = "",
    val version: String,
    val homepage: String = "",
)

fun BoardDto.toDomain(): Board = Board(
    fqbn = fqbn,
    name = name,
    packageId = packageId,
    packageVersion = packageVersion,
    uploadProtocol = uploadProtocol,
    options = options.map { BoardOption(it.id, it.label, it.values.map(OptionValueDto::value), it.defaultValue, it.required) },
)

fun PackageDto.toDomain(): PackageVersion = PackageVersion(id, name, version, maintainer)
