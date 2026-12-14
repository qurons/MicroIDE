package com.microide.feature.files

/**
 * A validated, normalized project-relative path (MI-022). Parsing rejects absolute paths, empty/`.`/`..`
 * segments and illegal characters — the path-traversal guard the acceptance requires. Segments may contain
 * letters, digits, `-`, `_`, `.` (for extensions like `main.ino`).
 */
class FilePath private constructor(val segments: List<String>) {

    val pathString: String = segments.joinToString("/")

    override fun toString(): String = pathString

    override fun equals(other: Any?): Boolean = other is FilePath && other.pathString == pathString

    override fun hashCode(): Int = pathString.hashCode()

    fun name(): String {
        if (segments.isEmpty()) throw FileOperationException(FileError.INVALID_PATH)
        return segments.last()
    }

    fun parent(): FilePath? = if (segments.size <= 1) null else FilePath(segments.dropLast(1))

    fun resolve(child: String): FilePath = of("$pathString/$child")

    companion object {
        private const val MAX_SEGMENTS = 32
        private const val MAX_SEGMENT_LEN = 128

        fun of(raw: String): FilePath {
            if (raw.isBlank()) throw FileOperationException(FileError.INVALID_PATH)
            if (raw.startsWith("/")) throw FileOperationException(FileError.TRAVERSAL)
            val parts = raw.split("/")
            if (parts.size > MAX_SEGMENTS) throw FileOperationException(FileError.INVALID_PATH)
            for (segment in parts) {
                if (segment == "..") throw FileOperationException(FileError.TRAVERSAL)
                if (segment.isEmpty() || segment == ".") throw FileOperationException(FileError.INVALID_PATH)
                if (segment.length > MAX_SEGMENT_LEN) throw FileOperationException(FileError.INVALID_PATH)
                for (c in segment) {
                    val ok = c.isLetterOrDigit() || c == '-' || c == '_' || c == '.'
                    if (!ok) throw FileOperationException(FileError.INVALID_PATH)
                }
            }
            return FilePath(parts)
        }
    }
}
