package com.microide.core.common.security

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.result.StorageKind

/** Metadata for one entry inside an imported archive (MI-150 / MI-023). */
data class ZipEntryMeta(
    val name: String,
    val uncompressedBytes: Long,
    val compressedBytes: Long = uncompressedBytes,
    val isDirectory: Boolean = false,
    val isSymlink: Boolean = false,
)

/** Archive safety limits blocking zip-slip, zip-bombs, and oversized imports (MI-150 / MI-023). */
data class ZipLimits(
    val maxEntries: Int = 500,
    val maxEntryBytes: Long = 2L * 1024L * 1024L,
    val maxTotalBytes: Long = 20L * 1024L * 1024L,
    val maxDepth: Int = 12,
    val maxCompressionRatio: Double = 100.0,
)

/** Normalized safe entry ready for extraction inside a project root. */
data class ValidatedZipEntry(
    val normalizedPath: String,
    val uncompressedBytes: Long,
    val isDirectory: Boolean,
)

/**
 * Pure ZIP archive entry validator (MI-150 / MI-023, MASVS-STORAGE / OWASP Zip-Slip).
 *
 * Rejects:
 * - absolute paths (`/etc/passwd`, `\windows\...`) and Windows drive letters (`C:\...`)
 * - path traversal (`..`, nested `a/../../evil`, backslash traversal `..\`)
 * - symlinks, control characters / null bytes, empty or duplicate normalized paths
 * - archive count, per-entry size, total size, nesting depth, and zip-bomb compression ratio violations
 */
object ZipEntryValidator {

    fun validate(entries: List<ZipEntryMeta>, limits: ZipLimits = ZipLimits()): AppResult<List<ValidatedZipEntry>> {
        if (entries.isEmpty()) {
            return AppResult.failure(AppError.Validation("archive", "empty_archive"))
        }
        if (entries.size > limits.maxEntries) {
            return AppResult.failure(
                AppError.Validation("archive", "too_many_entries", "${entries.size} > ${limits.maxEntries}"),
            )
        }
        val validated = mutableListOf<ValidatedZipEntry>()
        val seenPaths = mutableSetOf<String>()
        var totalBytes = 0L

        for (entry in entries) {
            if (entry.isSymlink) {
                return AppResult.failure(AppError.Storage(StorageKind.PATH_OUTSIDE_ROOT))
            }
            val normalized = normalizeSafePath(entry.name, limits.maxDepth)
                ?: return AppResult.failure(AppError.Storage(StorageKind.PATH_OUTSIDE_ROOT))

            if (!seenPaths.add(normalized)) {
                return AppResult.failure(AppError.Conflict("archive_entry", "duplicate entry: $normalized"))
            }
            if (entry.uncompressedBytes < 0 || entry.compressedBytes < 0) {
                return AppResult.failure(AppError.Validation("archive", "negative_size", normalized))
            }
            if (entry.uncompressedBytes > limits.maxEntryBytes) {
                return AppResult.failure(
                    AppError.Validation("archive", "entry_too_large", "$normalized (${entry.uncompressedBytes} B)"),
                )
            }
            if (entry.compressedBytes > 0 && entry.uncompressedBytes > 1024L) {
                val ratio = entry.uncompressedBytes.toDouble() / entry.compressedBytes.toDouble()
                if (ratio > limits.maxCompressionRatio) {
                    return AppResult.failure(
                        AppError.Validation("archive", "suspicious_compression_ratio", normalized),
                    )
                }
            }
            totalBytes += entry.uncompressedBytes
            if (totalBytes > limits.maxTotalBytes) {
                return AppResult.failure(
                    AppError.Validation("archive", "archive_too_large", "$totalBytes > ${limits.maxTotalBytes}"),
                )
            }
            validated += ValidatedZipEntry(normalized, entry.uncompressedBytes, entry.isDirectory)
        }
        return AppResult.success(validated)
    }

    internal fun normalizeSafePath(rawName: String, maxDepth: Int): String? {
        if (rawName.isEmpty()) return null
        if (rawName.any { it.code < 0x20 || it.code == 0x7F }) return null
        // Normalize both POSIX and Windows separators before checking traversal.
        val unified = rawName.replace('\\', '/')
        if (unified.startsWith('/')) return null
        // Reject Windows drive prefix (e.g. "C:/..." or "c:foo").
        if (unified.length >= 2 && unified[1] == ':' && unified[0].isLetter()) return null

        val trimmed = unified.trimEnd('/')
        if (trimmed.isEmpty()) return null
        val segments = trimmed.split('/')
        if (segments.size > maxDepth) return null
        for (segment in segments) {
            if (segment.isEmpty() || segment == "." || segment == "..") return null
        }
        return segments.joinToString("/")
    }
}
