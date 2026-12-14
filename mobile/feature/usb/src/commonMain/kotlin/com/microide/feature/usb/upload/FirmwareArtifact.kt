package com.microide.feature.usb.upload

/**
 * A firmware image to be flashed (MI-123). Produced by the cloud build (MI-114/118) and consumed by a
 * [FirmwareUploader]. [bytes] holds the image; later this can stream from object storage instead.
 * [sha256] (when present) is verified before flashing so a corrupt artifact never reaches the board.
 */
data class FirmwareArtifact(
    val boardFqbn: String,
    val fileName: String,
    val bytes: ByteArray,
    val sha256: String? = null,
) {
    val sizeBytes: Int get() = bytes.size

    override fun equals(other: Any?): Boolean =
        other is FirmwareArtifact && boardFqbn == other.boardFqbn && fileName == other.fileName &&
            sha256 == other.sha256 && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int {
        var result = boardFqbn.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + (sha256?.hashCode() ?: 0)
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}
