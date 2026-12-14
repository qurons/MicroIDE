package com.microide.feature.files

/** A node in the project file tree (MI-022). Directories carry children; files carry content lazily via read. */
data class FileNode(
    val name: String,
    val path: FilePath,
    val isDirectory: Boolean,
    val children: List<FileNode> = emptyList(),
)
