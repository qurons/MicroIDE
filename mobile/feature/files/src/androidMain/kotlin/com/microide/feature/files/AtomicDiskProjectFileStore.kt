package com.microide.feature.files

import java.io.File
import java.nio.charset.StandardCharsets

/**
 * App-private disk-backed [ProjectFileStore] for Android (MI-021 / SPEC-PROJ-001 v1.0 PROJ-FR-004,
 * PROJ-FR-006, PROJ-FR-008, PROJ-FR-012).
 *
 * Writes go to a sibling `.tmp` file first and atomically swap into place via rename so interrupted writes
 * never leave a partially written source file. Every resolved path is canonical-checked to stay inside
 * [rootDir].
 */
class AtomicDiskProjectFileStore(private val rootDir: File) : ProjectFileStore {

    private val canonicalRoot: String by lazy {
        rootDir.mkdirs()
        rootDir.canonicalPath
    }

    override fun createFile(path: FilePath, content: String): FileResult<Unit> = fileResultOf {
        val target = resolveSafe(path)
        if (target.exists()) {
            throw FileOperationException(if (target.isDirectory) FileError.IS_DIRECTORY else FileError.ALREADY_EXISTS)
        }
        target.parentFile?.mkdirs()
        atomicWrite(target, content)
    }

    override fun mkdir(path: FilePath): FileResult<Unit> = fileResultOf {
        val target = resolveSafe(path)
        if (target.exists()) {
            if (!target.isDirectory) throw FileOperationException(FileError.IS_DIRECTORY)
            return@fileResultOf
        }
        if (!target.mkdirs()) throw FileOperationException(FileError.IO)
    }

    override fun read(path: FilePath): FileResult<String> = fileResultOf {
        val target = resolveSafe(path)
        if (!target.exists()) throw FileOperationException(FileError.NOT_FOUND)
        if (target.isDirectory) throw FileOperationException(FileError.IS_DIRECTORY)
        target.readText(StandardCharsets.UTF_8)
    }

    override fun write(path: FilePath, content: String): FileResult<Unit> = fileResultOf {
        val target = resolveSafe(path)
        if (!target.exists()) throw FileOperationException(FileError.NOT_FOUND)
        if (target.isDirectory) throw FileOperationException(FileError.IS_DIRECTORY)
        atomicWrite(target, content)
    }

    override fun rename(path: FilePath, newName: String): FileResult<FilePath> = fileResultOf {
        val segment = FilePath.of(newName)
        if (segment.segments.size != 1) throw FileOperationException(FileError.INVALID_PATH)
        val source = resolveSafe(path)
        if (!source.exists()) throw FileOperationException(FileError.NOT_FOUND)
        val newPath = path.parent()?.resolve(segment.name()) ?: segment
        val dest = resolveSafe(newPath)
        if (dest.exists()) throw FileOperationException(FileError.ALREADY_EXISTS)
        if (!source.renameTo(dest)) throw FileOperationException(FileError.IO)
        newPath
    }

    override fun delete(path: FilePath): FileResult<Unit> = fileResultOf {
        val target = resolveSafe(path)
        if (!target.exists()) throw FileOperationException(FileError.NOT_FOUND)
        if (!target.deleteRecursively()) throw FileOperationException(FileError.IO)
    }

    override fun list(directory: FilePath?): FileResult<List<FileNode>> = fileResultOf {
        val dir = if (directory == null) {
            rootDir.mkdirs()
            rootDir
        } else {
            val resolved = resolveSafe(directory)
            if (!resolved.exists()) throw FileOperationException(FileError.NOT_FOUND)
            if (!resolved.isDirectory) throw FileOperationException(FileError.NOT_A_DIRECTORY)
            resolved
        }
        listDirectChildren(dir, directory?.pathString ?: "")
    }

    override fun tree(): FileResult<List<FileNode>> = fileResultOf {
        rootDir.mkdirs()
        buildTree(rootDir, "")
    }

    private fun listDirectChildren(dir: File, prefix: String): List<FileNode> {
        val kids = dir.listFiles()?.filterNot { it.name.endsWith(TMP_SUFFIX) } ?: return emptyList()
        return kids
            .mapNotNull { file ->
                val rel = if (prefix.isEmpty()) file.name else "$prefix/${file.name}"
                runCatching { FileNode(file.name, FilePath.of(rel), file.isDirectory) }.getOrNull()
            }
            .sortedWith(compareByDescending<FileNode> { it.isDirectory }.thenBy { it.name })
    }

    private fun buildTree(dir: File, prefix: String): List<FileNode> =
        listDirectChildren(dir, prefix).map { node ->
            if (node.isDirectory) {
                node.copy(children = buildTree(File(dir, node.name), node.path.pathString))
            } else {
                node
            }
        }

    private fun resolveSafe(path: FilePath): File {
        val candidate = File(rootDir, path.pathString)
        val canonical = candidate.canonicalPath
        if (canonical != canonicalRoot && !canonical.startsWith(canonicalRoot + File.separator)) {
            throw FileOperationException(FileError.TRAVERSAL)
        }
        return candidate
    }

    private fun atomicWrite(target: File, content: String) {
        val parent = target.parentFile ?: rootDir
        parent.mkdirs()
        val temp = File(parent, ".${target.name}.${System.nanoTime()}$TMP_SUFFIX")
        try {
            temp.writeText(content, StandardCharsets.UTF_8)
            if (!temp.renameTo(target)) {
                // Fallback on filesystems that disallow rename over existing file
                target.writeText(content, StandardCharsets.UTF_8)
                temp.delete()
            }
        } catch (e: Exception) {
            temp.delete()
            throw FileOperationException(FileError.IO)
        }
    }

    private companion object {
        const val TMP_SUFFIX = ".microide.tmp"
    }
}
