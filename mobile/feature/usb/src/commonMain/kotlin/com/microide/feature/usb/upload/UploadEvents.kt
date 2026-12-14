package com.microide.feature.usb.upload

import com.microide.core.common.result.AppError

/**
 * Progress / error model for an upload (MI-123). The UI renders only these events, so it never depends on a
 * concrete flashing library — the whole point of the abstraction. [Failed] carries a typed [AppError]
 * (device / unsupported / validation), never raw exception text.
 */
sealed interface UploadEvent {
    data class Started(val totalBytes: Int, val protocol: UploadProtocol) : UploadEvent
    data class Progress(val sentBytes: Int, val totalBytes: Int) : UploadEvent {
        val fraction: Float get() = if (totalBytes <= 0) 0f else (sentBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    }
    data object Handshaking : UploadEvent
    data object Verifying : UploadEvent
    data object Rebooting : UploadEvent
    data class Succeeded(val bytesSent: Int) : UploadEvent
    data class Failed(val error: AppError) : UploadEvent
}

/** Terminal outcome of an upload (MI-123). */
sealed interface UploadResult {
    data class Success(val bytesSent: Int) : UploadResult
    data class Cancelled(val bytesSent: Int) : UploadResult
    data class Failure(val error: AppError) : UploadResult

    val isSuccess: Boolean get() = this is Success
}
