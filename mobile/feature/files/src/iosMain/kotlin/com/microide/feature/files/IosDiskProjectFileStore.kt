@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.microide.feature.files

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

/**
 * Atomic disk-backed [ProjectFileStore] for iOS (MI-021 / MI-162).
 *
 * Uses `NSFileManager` inside the app's sandboxed Documents/workspace directory and writes files via
 * `NSString.writeToFile(..., atomically = true, encoding = NSUTF8StringEncoding)` so interrupted writes
 * never corrupt sketches.
 */
class IosDiskProjectFileStore(private val rootDirPath: String) : ProjectFileStore {

    private val fm: NSFileManager = NSFileManager.defaultManager

    init {
        fm.createDirectoryAtPath(rootDirPath, withIntermediateDirectories = true, attributes = null, error = null)
    }

    override fun createFile(path: FilePath, content: String): FileResult<Unit> = fileResultOf {
        val full = resolve(path)
        when (entryState(full)) {
            EntryState.FILE -> throw FileOperationException(FileError.ALREADY_EXISTS)
            EntryState.DIRECTORY -> throw FileOperationException(FileError.IS_DIRECTORY)
            EntryState.MISSING -> {
                val parent = full.substringBeforeLast('/')
                fm.createDirectoryAtPath(parent, withIntermediateDirectories = true, attributes = null, error = null)
                writeAtomic(full, content)
            }
        }
    }

    override fun mkdir(path: FilePath): FileResult<Unit> = fileResultOf {
        val full = resolve(path)
        when (entryState(full)) {
            EntryState.FILE -> throw FileOperationException(FileError.IS_DIRECTORY)
            EntryState.DIRECTORY -> Unit
            EntryState.MISSING -> {
                val ok = fm.createDirectoryAtPath(full, withIntermediateDirectories = true, attributes = null, error = null)
                if (!ok) throw FileOperationException(FileError.IO)
            }
        }
    }

    override fun read(path: FilePath): FileResult<String> = fileResultOf {
        val full = resolve(path)
        when (entryState(full)) {
            EntryState.MISSING -> throw FileOperationException(FileError.NOT_FOUND)
            EntryState.DIRECTORY -> throw FileOperationException(FileError.IS_DIRECTORY)
            EntryState.FILE -> {
                NSString.stringWithContentsOfFile(full, encoding = NSUTF8StringEncoding, error = null)
                    ?: throw FileOperationException(FileError.IO)
            }
        }
    }

    override fun write(path: FilePath, content: String): FileResult<Unit> = fileResultOf {
        val full = resolve(path)
        when (entryState(full)) {
            EntryState.MISSING -> throw FileOperationException(FileError.NOT_FOUND)
            EntryState.DIRECTORY -> throw FileOperationException(FileError.IS_DIRECTORY)
            EntryState.FILE -> writeAtomic(full, content)
        }
    }

    override fun rename(path: FilePath, newName: String): FileResult<FilePath> = fileResultOf {
        val newSegment = FilePath.of(newName)
        if (newSegment.segments.size != 1) throw FileOperationException(FileError.INVALID_PATH)
        val src = resolve(path)
        if (entryState(src) == EntryState.MISSING) throw FileOperationException(FileError.NOT_FOUND)
        val targetPath = path.parent()?.resolve(newSegment.name()) ?: newSegment
        val dst = resolve(targetPath)
        if (entryState(dst) != EntryState.MISSING) throw FileOperationException(FileError.ALREADY_EXISTS)
        val ok = fm.moveItemAtPath(src, toPath = dst, error = null)
        if (!ok) throw FileOperationException(FileError.IO)
        targetPath
    }

    override fun delete(path: FilePath): FileResult<Unit> = fileResultOf {
        val full = resolve(path)
        if (entryState(full) == EntryState.MISSING) throw FileOperationException(FileError.NOT_FOUND)
        val ok = fm.removeItemAtPath(full, error = null)
        if (!ok) throw FileOperationException(FileError.IO)
    }

    override fun list(directory: FilePath?): FileResult<List<FileNode>> = fileResultOf {
        val dirFull = if (directory == null) rootDirPath else resolve(directory)
        when (entryState(dirFull)) {
            EntryState.MISSING -> throw FileOperationException(FileError.NOT_FOUND)
            EntryState.FILE -> throw FileOperationException(FileError.NOT_A_DIRECTORY)
            EntryState.DIRECTORY -> listChildren(dirFull, directory)
        }
    }

    override fun tree(): FileResult<List<FileNode>> = fileResultOf { buildTree(rootDirPath, null) }

    private fun buildTree(dirFull: String, relParent: FilePath?): List<FileNode> =
        listChildren(dirFull, relParent).map { node ->
            if (node.isDirectory) {
                node.copy(children = buildTree("$dirFull/${node.name}", node.path))
            } else {
                node
            }
        }

    private fun listChildren(dirFull: String, relParent: FilePath?): List<FileNode> {
        val raw = fm.contentsOfDirectoryAtPath(dirFull, error = null) ?: return emptyList()
        return raw.mapNotNull { entry ->
            val name = entry?.toString() ?: return@mapNotNull null
            if (name.startsWith(".")) return@mapNotNull null
            val childFull = "$dirFull/$name"
            val isDir = entryState(childFull) == EntryState.DIRECTORY
            val childRel = relParent?.resolve(name) ?: FilePath.of(name)
            FileNode(name = name, path = childRel, isDirectory = isDir)
        }.sortedWith(compareByDescending<FileNode> { it.isDirectory }.thenBy { it.name })
    }

    private fun writeAtomic(fullPath: String, content: String) {
        val ns = NSString.create(string = content)
        val ok = ns.writeToFile(fullPath, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        if (!ok) throw FileOperationException(FileError.IO)
    }

    private fun resolve(path: FilePath): String = "$rootDirPath/${path.pathString}"

    private enum class EntryState { MISSING, FILE, DIRECTORY }

    private fun entryState(fullPath: String): EntryState = memScoped {
        val isDir = alloc<BooleanVar>()
        val exists = fm.fileExistsAtPath(fullPath, isDirectory = isDir.ptr)
        when {
            !exists -> EntryState.MISSING
            isDir.value -> EntryState.DIRECTORY
            else -> EntryState.FILE
        }
    }
}
