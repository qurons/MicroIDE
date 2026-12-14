package com.microide.feature.project

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.core.common.security.ZipEntryMeta
import com.microide.core.common.security.ZipEntryValidator
import com.microide.core.common.security.ZipLimits

/** Decoded & validated project archive produced by [ProjectArchiveCodec.importZip] (MI-023). */
data class ImportedProjectArchive(
    val manifest: ProjectManifest,
    val files: Map<String, ByteArray>,
)

/**
 * Pure KMP ZIP export/import codec (MI-023) using standard stored PKZIP (method 0 + IEEE 802.3 CRC-32) so it
 * runs identically on Android and iOS without external libraries.
 *
 * Security (MI-150 / PROJ-FR-008 / PROJ-FR-011):
 * - Every entry in an imported archive is validated by [ZipEntryValidator] before extraction (blocking
 *   `../`, `..\`, absolute paths, drive letters, symlinks, zip-bombs, and count/size limits).
 * - Manifest `microide.json` is required and schema-validated; malformed archives are safely rejected.
 */
object ProjectArchiveCodec {

    private const val LOCAL_HEADER_SIG = 0x04034B50
    private const val CENTRAL_HEADER_SIG = 0x02014B50
    private const val EOCD_SIG = 0x06054B50

    fun exportZip(
        manifest: ProjectManifest,
        files: Map<String, ByteArray>,
        limits: ZipLimits = ZipLimits(),
    ): AppResult<ByteArray> {
        val validManifest = when (val res = manifest.validate()) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return res
        }
        val allFiles = linkedMapOf<String, ByteArray>()
        allFiles[ProjectManifest.MANIFEST_FILENAME] = validManifest.encodeJson().encodeToByteArray()
        for ((path, bytes) in files.entries.sortedBy { it.key }) {
            if (path == ProjectManifest.MANIFEST_FILENAME) continue
            allFiles[path] = bytes
        }
        val metas = allFiles.map { (name, bytes) -> ZipEntryMeta(name, bytes.size.toLong(), bytes.size.toLong()) }
        val validated = ZipEntryValidator.validate(metas, limits)
        if (validated is AppResult.Failure) return validated

        return AppResult.success(encodeStoredZip(allFiles))
    }

    fun importZip(zipBytes: ByteArray, limits: ZipLimits = ZipLimits()): AppResult<ImportedProjectArchive> {
        val rawEntries = parseStoredZip(zipBytes)
            ?: return AppResult.failure(AppError.Validation("archive", "malformed_zip", "Invalid or unsupported ZIP archive"))

        val metas = rawEntries.map { e ->
            ZipEntryMeta(
                name = e.name,
                uncompressedBytes = e.uncompressedSize,
                compressedBytes = e.compressedSize,
                isDirectory = e.name.endsWith('/'),
                isSymlink = e.isSymlink,
            )
        }
        val validated = when (val res = ZipEntryValidator.validate(metas, limits)) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return res
        }

        val extracted = linkedMapOf<String, ByteArray>()
        for (i in rawEntries.indices) {
            val safe = validated[i]
            val raw = rawEntries[i]
            if (safe.isDirectory) continue
            if (crc32(raw.data) != raw.crc32) {
                return AppResult.failure(AppError.Validation("archive", "corrupted_crc", "CRC mismatch for ${safe.normalizedPath}"))
            }
            extracted[safe.normalizedPath] = raw.data
        }

        val manifestBytes = extracted.remove(ProjectManifest.MANIFEST_FILENAME)
            ?: return AppResult.failure(
                AppError.Validation("manifest", "missing_manifest", "Archive missing ${ProjectManifest.MANIFEST_FILENAME}"),
            )
        val manifest = when (val res = ProjectManifest.decodeAndValidate(manifestBytes.decodeToString())) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return res
        }
        return AppResult.success(ImportedProjectArchive(manifest, extracted))
    }

    private data class RawZipEntry(
        val name: String,
        val crc32: Int,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val isSymlink: Boolean,
        val data: ByteArray,
    )

    internal fun encodeStoredZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteBufferWriter()
        val central = ByteBufferWriter()
        var count = 0

        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val crc = crc32(data)
            val localOffset = out.size

            // Local file header (30 bytes + name + data)
            out.writeIntLE(LOCAL_HEADER_SIG)
            out.writeShortLE(20) // version needed
            out.writeShortLE(0x0800) // UTF-8 flag
            out.writeShortLE(0) // method 0 = stored
            out.writeShortLE(0) // mod time
            out.writeShortLE(0) // mod date
            out.writeIntLE(crc)
            out.writeIntLE(data.size)
            out.writeIntLE(data.size)
            out.writeShortLE(nameBytes.size)
            out.writeShortLE(0) // extra len
            out.writeBytes(nameBytes)
            out.writeBytes(data)

            // Central directory header (46 bytes + name)
            central.writeIntLE(CENTRAL_HEADER_SIG)
            central.writeShortLE(20) // version made by
            central.writeShortLE(20) // version needed
            central.writeShortLE(0x0800) // UTF-8
            central.writeShortLE(0) // stored
            central.writeShortLE(0)
            central.writeShortLE(0)
            central.writeIntLE(crc)
            central.writeIntLE(data.size)
            central.writeIntLE(data.size)
            central.writeShortLE(nameBytes.size)
            central.writeShortLE(0) // extra
            central.writeShortLE(0) // comment
            central.writeShortLE(0) // disk start
            central.writeShortLE(0) // internal attrs
            central.writeIntLE(0) // external attrs
            central.writeIntLE(localOffset)
            central.writeBytes(nameBytes)
            count++
        }

        val centralOffset = out.size
        val centralBytes = central.toByteArray()
        out.writeBytes(centralBytes)

        // End of central directory (22 bytes)
        out.writeIntLE(EOCD_SIG)
        out.writeShortLE(0)
        out.writeShortLE(0)
        out.writeShortLE(count)
        out.writeShortLE(count)
        out.writeIntLE(centralBytes.size)
        out.writeIntLE(centralOffset)
        out.writeShortLE(0)
        return out.toByteArray()
    }

    private fun parseStoredZip(bytes: ByteArray): List<RawZipEntry>? {
        if (bytes.size < 22) return null
        // Locate End of Central Directory signature near the tail
        var eocdPos = -1
        val minPos = (bytes.size - 22 - 65535).coerceAtLeast(0)
        for (pos in bytes.size - 22 downTo minPos) {
            if (readIntLE(bytes, pos) == EOCD_SIG) {
                eocdPos = pos
                break
            }
        }
        if (eocdPos < 0) return null
        val entryCount = readShortLE(bytes, eocdPos + 10)
        val centralSize = readIntLE(bytes, eocdPos + 12)
        val centralOffset = readIntLE(bytes, eocdPos + 16)
        if (centralOffset < 0 || centralSize < 0 || centralOffset + centralSize > eocdPos) return null

        val result = mutableListOf<RawZipEntry>()
        var cursor = centralOffset
        for (i in 0 until entryCount) {
            if (cursor + 46 > centralOffset + centralSize) return null
            if (readIntLE(bytes, cursor) != CENTRAL_HEADER_SIG) return null
            val method = readShortLE(bytes, cursor + 10)
            val crc = readIntLE(bytes, cursor + 16)
            val compSize = readIntLE(bytes, cursor + 20).toLong() and 0xFFFFFFFFL
            val uncompSize = readIntLE(bytes, cursor + 24).toLong() and 0xFFFFFFFFL
            val nameLen = readShortLE(bytes, cursor + 28)
            val extraLen = readShortLE(bytes, cursor + 30)
            val commentLen = readShortLE(bytes, cursor + 32)
            val externalAttrs = readIntLE(bytes, cursor + 38)
            val localOffset = readIntLE(bytes, cursor + 42)
            if (cursor + 46 + nameLen + extraLen + commentLen > centralOffset + centralSize) return null
            val name = bytes.copyOfRange(cursor + 46, cursor + 46 + nameLen).decodeToString()
            val unixMode = (externalAttrs ushr 16) and 0xF000
            val isSymlink = unixMode == 0xA000

            // Only stored entries (method 0) are decoded directly; deflated entries are still checked for metadata
            if (method != 0) return null
            if (localOffset < 0 || localOffset + 30 > bytes.size) return null
            if (readIntLE(bytes, localOffset) != LOCAL_HEADER_SIG) return null
            val localNameLen = readShortLE(bytes, localOffset + 26)
            val localExtraLen = readShortLE(bytes, localOffset + 28)
            val dataStart = localOffset + 30 + localNameLen + localExtraLen
            if (dataStart < 0 || dataStart + compSize > bytes.size) return null
            val data = bytes.copyOfRange(dataStart, dataStart + compSize.toInt())

            result += RawZipEntry(name, crc, compSize, uncompSize, isSymlink, data)
            cursor += 46 + nameLen + extraLen + commentLen
        }
        return result
    }

    private fun readShortLE(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or ((b[offset + 1].toInt() and 0xFF) shl 8)

    private fun readIntLE(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)

    private fun crc32(data: ByteArray): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (byte in data) {
            crc = crc xor (byte.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 1) != 0) (crc ushr 1) xor 0xEDB88320.toInt() else crc ushr 1
            }
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    private class ByteBufferWriter {
        private var buf = ByteArray(256)
        var size: Int = 0
            private set

        private fun ensure(extra: Int) {
            if (size + extra <= buf.size) return
            var next = buf.size * 2
            while (next < size + extra) next *= 2
            buf = buf.copyOf(next)
        }

        fun writeShortLE(v: Int) {
            ensure(2)
            buf[size++] = (v and 0xFF).toByte()
            buf[size++] = ((v ushr 8) and 0xFF).toByte()
        }

        fun writeIntLE(v: Int) {
            ensure(4)
            buf[size++] = (v and 0xFF).toByte()
            buf[size++] = ((v ushr 8) and 0xFF).toByte()
            buf[size++] = ((v ushr 16) and 0xFF).toByte()
            buf[size++] = ((v ushr 24) and 0xFF).toByte()
        }

        fun writeBytes(data: ByteArray) {
            ensure(data.size)
            data.copyInto(buf, size)
            size += data.size
        }

        fun toByteArray(): ByteArray = buf.copyOf(size)
    }
}
