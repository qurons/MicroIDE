package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError
import com.microide.core.common.result.AppResult

/**
 * Tunables for one upload (MI-123). Protocol-agnostic fields live here; protocol-specific extras are
 * carried by the concrete uploader. Defaults match common ESP32 / Arduino serial flashing.
 */
data class UploadOptions(
    val baudRate: Int = 921_600,
    val verify: Boolean = true,
    val resetBeforeUpload: Boolean = true,
    val flashAddress: Long = 0L,
    val timeoutSeconds: Int = 120,
    val chunkSize: Int = 1024,
) {
    fun validate(): AppResult<UploadOptions> {
        if (baudRate <= 0) {
            return AppResult.failure(AppError.Validation("baudRate", "upload.baud_rate"))
        }
        if (chunkSize <= 0) {
            return AppResult.failure(AppError.Validation("chunkSize", "upload.chunk_size"))
        }
        if (timeoutSeconds <= 0) {
            return AppResult.failure(AppError.Validation("timeoutSeconds", "upload.timeout"))
        }
        if (flashAddress < 0) {
            return AppResult.failure(AppError.Validation("flashAddress", "upload.flash_address"))
        }
        return AppResult.success(this)
    }
}
