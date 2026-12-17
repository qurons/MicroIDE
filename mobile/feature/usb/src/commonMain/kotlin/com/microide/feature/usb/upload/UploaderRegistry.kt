package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError

/**
 * Resolves which [FirmwareUploader] handles a given artifact (MI-123 board/protocol matching). Returns an
 * explicit, typed outcome — including a clear [UnsupportedProtocol] — instead of silently failing, so the UI
 * can tell the user "this board's protocol is not supported" (acceptance criterion).
 */
class UploaderRegistry(private val uploaders: List<FirmwareUploader>) {

    sealed interface Resolution {
        data class Supported(val uploader: FirmwareUploader) : Resolution
        /** FQBN does not map to any known upload protocol. */
        data class UnsupportedProtocol(val boardFqbn: String) : Resolution
        /** Protocol is known but no uploader is registered for it yet (e.g. before MI-125). */
        data class NoUploaderForProtocol(val protocol: UploadProtocol) : Resolution
    }

    fun resolve(artifact: FirmwareArtifact): Resolution {
        val protocol = artifact.protocol ?: UploadProtocol.fromFqbn(artifact.boardFqbn)
            ?: return Resolution.UnsupportedProtocol(artifact.boardFqbn)
        val uploader = uploaders.firstOrNull { it.protocol == protocol && it.supports(artifact) }
            ?: return Resolution.NoUploaderForProtocol(protocol)
        return Resolution.Supported(uploader)
    }

    /** Maps an unsupported resolution to a typed error for UI / logging. */
    fun errorFor(resolution: Resolution): AppError? = when (resolution) {
        is Resolution.Supported -> null
        is Resolution.UnsupportedProtocol -> AppError.Unsupported("upload.protocol.${resolution.boardFqbn}")
        is Resolution.NoUploaderForProtocol -> AppError.Unsupported("upload.uploader.${resolution.protocol.id}")
    }
}
