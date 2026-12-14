package com.microide.feature.files

interface ProjectFileStore {
    fun createFile(path: FilePath, content: String): FileResult<Unit>
    fun mkdir(path: FilePath): FileResult<Unit>
    fun read(path: FilePath): FileResult<String>
    fun write(path: FilePath, content: String): FileResult<Unit>
    fun rename(path: FilePath, newName: String): FileResult<FilePath>
    fun delete(path: FilePath): FileResult<Unit>
    fun list(directory: FilePath?): FileResult<List<FileNode>>
    fun tree(): FileResult<List<FileNode>>
}

/**
 * In-memory hierarchical project file store (MI-022 PoC). Every path is validated by {@link FilePath}
 * (traversal / illegal-char guard); operations return typed {@link FileResult} errors the UI can display.
 * Real persistence (app-private dir vs SAF, MI-021 PROJ-OQ-001) swaps in behind the same interface.
 */
class InMemoryProjectFileStore : ProjectFileStore {

    private class Node(val isDir: Boolean, var content: String = "")

    private val nodes = LinkedHashMap<String, Node>()

    override fun createFile(path: FilePath, content: String): FileResult<Unit> = fileResultOf {
        val existing = nodes[path.pathString]
        if (existing != null) {
            throw FileOperationException(if (existing.isDir) FileError.IS_DIRECTORY else FileError.ALREADY_EXISTS)
        }
        ensureAncestors(path)
        nodes[path.pathString] = Node(isDir = false, content = content)
    }

    override fun mkdir(path: FilePath): FileResult<Unit> = fileResultOf {
        val existing = nodes[path.pathString]
        if (existing != null) {
            if (!existing.isDir) throw FileOperationException(FileError.IS_DIRECTORY)
            return@fileResultOf
        }
        ensureAncestors(path)
        nodes[path.pathString] = Node(isDir = true)
    }

    override fun read(path: FilePath): FileResult<String> = fileResultOf {
        val node = nodes[path.pathString] ?: throw FileOperationException(FileError.NOT_FOUND)
        if (node.isDir) throw FileOperationException(FileError.IS_DIRECTORY)
        node.content
    }

    override fun write(path: FilePath, content: String): FileResult<Unit> = fileResultOf {
        val node = nodes[path.pathString] ?: throw FileOperationException(FileError.NOT_FOUND)
        if (node.isDir) throw FileOperationException(FileError.IS_DIRECTORY)
        node.content = content
    }

    override fun rename(path: FilePath, newName: String): FileResult<FilePath> = fileResultOf {
        val newSegment = FilePath.of(newName)
        if (newSegment.segments.size != 1) throw FileOperationException(FileError.INVALID_PATH)
        val oldKey = path.pathString
        val node = nodes[oldKey] ?: throw FileOperationException(FileError.NOT_FOUND)
        val target = path.parent()?.resolve(newSegment.name()) ?: newSegment
        val newKey = target.pathString
        if (nodes.containsKey(newKey)) throw FileOperationException(FileError.ALREADY_EXISTS)

        val moving = nodes.keys.filter { it == oldKey || it.startsWith("$oldKey/") }
        for (key in moving) {
            val moved = nodes.remove(key)!!
            nodes[newKey + key.substring(oldKey.length)] = moved
        }
        target
    }

    override fun delete(path: FilePath): FileResult<Unit> = fileResultOf {
        val key = path.pathString
        if (!nodes.containsKey(key)) throw FileOperationException(FileError.NOT_FOUND)
        val doomed = nodes.keys.filter { it == key || it.startsWith("$key/") }
        doomed.forEach { nodes.remove(it) }
    }

    override fun list(directory: FilePath?): FileResult<List<FileNode>> = fileResultOf {
        val prefix = directory?.pathString ?: ""
        if (directory != null) {
            val dir = nodes[prefix] ?: throw FileOperationException(FileError.NOT_FOUND)
            if (!dir.isDir) throw FileOperationException(FileError.NOT_A_DIRECTORY)
        }
        childrenOf(prefix)
    }

    override fun tree(): FileResult<List<FileNode>> = fileResultOf { buildNodes("") }

    private fun childrenOf(prefix: String): List<FileNode> =
        nodes.keys
            .filter { it != prefix && it.substringBeforeLast("/", "") == prefix }
            .map { FileNode(it.substringAfterLast("/"), FilePath.of(it), nodes[it]!!.isDir) }
            .sortedWith(compareByDescending<FileNode> { it.isDirectory }.thenBy { it.name })

    private fun buildNodes(prefix: String): List<FileNode> =
        childrenOf(prefix).map { child ->
            if (child.isDirectory) child.copy(children = buildNodes(child.path.pathString)) else child
        }

    private fun ensureAncestors(path: FilePath) {
        var acc = ""
        for (segment in path.segments.dropLast(1)) {
            acc = if (acc.isEmpty()) segment else "$acc/$segment"
            if (!nodes.containsKey(acc)) nodes[acc] = Node(isDir = true)
        }
    }
}
