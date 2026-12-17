package com.microide.feature.usb.upload

/**
 * A firmware image to be flashed (MI-123). Produced by the cloud build (MI-114/118) or the on-device
 * offline build, and consumed by a [FirmwareUploader].
 *
 * - AVR: [bytes] is the Intel HEX text (`.hex`) or a raw binary; uploaders decode HEX themselves.
 * - ESP: [regions] lists every image with its flash offset (bootloader, partition table, boot_app0, app).
 *   When empty, [bytes] is written at `UploadOptions.flashAddress`.
 *
 * [protocol] overrides the FQBN-based protocol guess; [sha256] (when present) is verified before flashing.
 */
data class FirmwareArtifact(
    val boardFqbn: String,
    val fileName: String,
    val bytes: ByteArray,
    val sha256: String? = null,
    val protocol: UploadProtocol? = null,
    val regions: List<FlashRegion> = emptyList(),
    /** Bootloader baud rate from the board definition (e.g. 57600 for old Nano bootloaders). */
    val uploadSpeed: Int? = null,
) {
    val sizeBytes: Int get() = if (regions.isEmpty()) bytes.size else regions.sumOf { it.bytes.size }

    override fun equals(other: Any?): Boolean =
        other is FirmwareArtifact && boardFqbn == other.boardFqbn && fileName == other.fileName &&
            sha256 == other.sha256 && protocol == other.protocol && regions == other.regions &&
            uploadSpeed == other.uploadSpeed && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int {
        var result = boardFqbn.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + (sha256?.hashCode() ?: 0)
        result = 31 * result + (protocol?.hashCode() ?: 0)
        result = 31 * result + regions.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

/** One image written at [offset] in SPI flash (ESP multi-image uploads). */
data class FlashRegion(val offset: Int, val name: String, val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is FlashRegion && offset == other.offset && name == other.name && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = 31 * (31 * offset + name.hashCode()) + bytes.contentHashCode()
}
