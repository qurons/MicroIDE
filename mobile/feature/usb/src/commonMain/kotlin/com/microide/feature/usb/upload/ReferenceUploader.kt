package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult
import com.microide.feature.usb.serial.SerialTransport
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive

/**
 * Reference [FirmwareUploader] that drives the full progress / error / cancellation contract over a
 * [SerialTransport] by streaming the artifact in chunks. It is intentionally protocol-neutral (no
 * bootloader command framing): its purpose is to prove the abstraction — the UI consumes [UploadEvent]s and
 * an [UploadResult], independent of any concrete flashing library (MI-123 acceptance). The real
 * `EspSerialUploader` / `Stk500Uploader` (MI-124 / MI-125) reuse this streaming + event skeleton and add the
 * chip-specific SLIP / STK500 command sequence on top of [SlipCodec].
 */
class ReferenceUploader(override val protocol: UploadProtocol) : FirmwareUploader {

    override fun supports(artifact: FirmwareArtifact): Boolean =
        UploadProtocol.fromFqbn(artifact.boardFqbn) == protocol

    override suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult {
        (options.validate() as? AppResult.Failure)?.let { return fail(it.error, onEvent) }
        if (artifact.bytes.isEmpty()) {
            return fail(AppError.Validation("bytes", "upload.empty_artifact"), onEvent)
        }

        val total = artifact.bytes.size
        onEvent(UploadEvent.Started(total, protocol))
        onEvent(UploadEvent.Handshaking)

        var sent = 0
        val chunk = options.chunkSize
        while (sent < total) {
            if (!coroutineContext.isActive) return UploadResult.Cancelled(sent)
            val end = minOf(sent + chunk, total)
            val write = transport.write(artifact.bytes.copyOfRange(sent, end))
            if (write is AppResult.Failure) return fail(write.error, onEvent)
            sent = end
            onEvent(UploadEvent.Progress(sent, total))
        }

        if (options.verify) onEvent(UploadEvent.Verifying)
        onEvent(UploadEvent.Rebooting)
        onEvent(UploadEvent.Succeeded(sent))
        return UploadResult.Success(sent)
    }

    private fun fail(error: AppError, onEvent: (UploadEvent) -> Unit): UploadResult {
        onEvent(UploadEvent.Failed(error))
        return UploadResult.Failure(error)
    }
}
