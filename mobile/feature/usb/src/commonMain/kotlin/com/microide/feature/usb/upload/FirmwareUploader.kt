package com.microide.feature.usb.upload

import com.microide.feature.usb.serial.SerialTransport

/**
 * Contract for flashing a firmware image over a [SerialTransport] (MI-123, TAD §10.1/§10.3). The UI and the
 * build pipeline depend only on this interface and the [UploadEvent] stream — never on a concrete flashing
 * library — so ESP-STK500 / esptool / future vendor uploaders are swappable implementations (ADR-0009 style
 * seam). Implementations must emit a monotonic [UploadEvent.Progress] sequence and always terminate with
 * exactly one of Succeeded / Failed.
 */
interface FirmwareUploader {
    val protocol: UploadProtocol

    /** True when this uploader can flash [artifact] (board/arch compatibility check). */
    fun supports(artifact: FirmwareArtifact): Boolean

    /**
     * Flash [artifact] over [transport], reporting stages through [onEvent]. Must be safe to call after a
     * prior failure (fresh transport). Returns a terminal [UploadResult]; the transport is NOT closed here —
     * connection lifecycle belongs to the caller.
     */
    suspend fun upload(
        transport: SerialTransport,
        artifact: FirmwareArtifact,
        options: UploadOptions,
        onEvent: (UploadEvent) -> Unit,
    ): UploadResult
}
